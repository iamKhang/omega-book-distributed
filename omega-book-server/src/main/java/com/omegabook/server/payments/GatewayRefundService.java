package com.omegabook.server.payments;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ThreadLocalRandom;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import com.omegabook.common.enums.GatewayRefundStatus;
import com.omegabook.common.enums.PaymentAttemptStatus;
import com.omegabook.common.enums.PaymentIssue;
import com.omegabook.common.enums.PaymentProvider;
import com.omegabook.common.enums.RefundStatus;
import com.omegabook.common.error.ApiErrorCode;
import com.omegabook.server.common.ApiException;
import com.omegabook.server.common.TransactionRetry;
import com.omegabook.server.domain.Employee;
import com.omegabook.server.domain.GatewayRefund;
import com.omegabook.server.domain.PaymentAttempt;
import com.omegabook.server.domain.ReturnOrder;
import com.omegabook.server.payments.gateway.GatewayException;
import com.omegabook.server.payments.gateway.PaymentGateway;
import com.omegabook.server.payments.gateway.PaymentGateway.RefundRequest;
import com.omegabook.server.payments.gateway.PaymentGateway.RefundResult;
import com.omegabook.server.payments.gateway.PaymentGateway.RefundState;
import com.omegabook.server.repository.EmployeeRepository;
import com.omegabook.server.repository.GatewayRefundRepository;
import com.omegabook.server.repository.PaymentAttemptRepository;
import com.omegabook.server.repository.ReturnOrderRepository;

import jakarta.persistence.EntityManager;

/**
 * Hoàn tiền qua cổng (MoMo). Đơn đổi trả của hoá đơn trả bằng MoMo có tiền hoàn: sau khi đơn được xác nhận, server
 * gửi lệnh hoàn qua MoMo; thành công thì khoản hoàn của đơn thành "đã hoàn" (mã giao dịch hoàn của MoMo). Lỗi thì
 * khoản hoàn vẫn chờ: kế toán gửi lại, hoặc chuyển khoản tay như hoá đơn thường. Mất kết nối khi gửi: chưa rõ kết
 * quả, tác vụ nền hỏi lại MoMo (không gửi lại lệnh mới, tránh hoàn hai lần).
 * <p>
 * payOS không có API hoàn tiền cho link thanh toán: hoá đơn PayOS hoàn bằng chuyển khoản tay (khoản chờ hoàn của kế
 * toán, như hoá đơn tiền mặt).
 */
@Service
public class GatewayRefundService {

	private static final Logger log = LoggerFactory.getLogger(GatewayRefundService.class);

	private final GatewayRefundRepository refunds;
	private final PaymentAttemptRepository attempts;
	private final ReturnOrderRepository returnOrders;
	private final EmployeeRepository employees;
	private final PaymentGateways gateways;
	private final PaymentAudit audit;
	private final TransactionRetry transactionRetry;
	private final EntityManager entityManager;
	private final Clock clock;

	public GatewayRefundService(GatewayRefundRepository refunds, PaymentAttemptRepository attempts,
			ReturnOrderRepository returnOrders, EmployeeRepository employees, PaymentGateways gateways,
			PaymentAudit audit, TransactionRetry transactionRetry, EntityManager entityManager, Clock clock) {
		this.refunds = refunds;
		this.attempts = attempts;
		this.returnOrders = returnOrders;
		this.employees = employees;
		this.gateways = gateways;
		this.audit = audit;
		this.transactionRetry = transactionRetry;
		this.entityManager = entityManager;
		this.clock = clock;
	}

	/**
	 * Lần thanh toán qua cổng của hoá đơn, nếu hoàn được qua cổng: cổng có API hoàn, đã có mã giao dịch của cổng, cổng
	 * đang bật.
	 */
	public Optional<PaymentAttempt> refundableAttemptOf(String orderId) {
		return attempts.findByOrderId(orderId).filter(this::refundable);
	}

	private boolean refundable(PaymentAttempt attempt) {
		PaymentGateway gateway = gateways.get(attempt.getProvider());
		return gateway != null && gateway.enabled() && gateway.supportsRefund()
				&& attempt.getStatus() == PaymentAttemptStatus.PAID && attempt.getProviderTransactionId() != null
				&& attempt.getProviderTransactionId().chars().allMatch(Character::isDigit);
	}

	/**
	 * Sau khi đơn đổi trả được xác nhận (transaction đã commit): hoá đơn trả bằng cổng có API hoàn thì gửi lệnh hoàn.
	 * Không ném lỗi: đơn đã xác nhận, lỗi hoàn tiền được ghi lại để xử lí.
	 */
	public void afterReturnApproved(String returnOrderId, String employeeId) {
		try {
			Long refundId = transactionRetry.execute(() -> {
				ReturnOrder order = returnOrders.findForUpdate(returnOrderId).orElseThrow();
				if (order.getRefundStatus() != RefundStatus.PENDING || order.getRefund() <= 0
						|| refunds.findByReturnOrderId(returnOrderId).isPresent()) {
					return null;
				}
				Optional<PaymentAttempt> attempt = refundableAttemptOf(order.getBill().getOrderId());
				if (attempt.isEmpty()) {
					return null;
				}
				double remaining = attempt.get().getPaidAmount() - refunds.committedOf(attempt.get().getAttemptId());
				if (order.getRefund() > remaining + 0.5) {
					log.warn("Đơn {}: số tiền hoàn lớn hơn số còn lại của giao dịch {}", returnOrderId,
							attempt.get().getAttemptId());
					return null;
				}
				GatewayRefund refund = new GatewayRefund(attempt.get(), returnOrderId, order.getRefund(),
						GatewayRefundStatus.PENDING, refundOrderId(), employee(employeeId),
						LocalDateTime.now(clock));
				entityManager.persist(refund);
				entityManager.flush();
				return refund.getId();
			});
			if (refundId != null) {
				send(refundId, employeeId);
			}
		} catch (RuntimeException e) {
			log.error("Không gửi được lệnh hoàn qua cổng cho đơn {}", returnOrderId, e);
		}
	}

	/** Kế toán gửi lại lệnh hoàn qua cổng bị lỗi của một đơn đổi trả. */
	public GatewayRefundStatus retryReturn(String returnOrderId, String employeeId) {
		GatewayRefund refund = refunds.findByReturnOrderId(returnOrderId)
				.orElseThrow(() -> new ApiException(ApiErrorCode.GATEWAY_REFUND_NOT_ALLOWED,
						"Đơn " + returnOrderId + " không hoàn qua cổng thanh toán"));
		return retry(refund.getId(), employeeId);
	}

	GatewayRefundStatus retry(Long refundId, String employeeId) {
		transactionRetry.execute(() -> {
			GatewayRefund refund = refunds.findForUpdate(refundId).orElseThrow();
			if (refund.getStatus() != GatewayRefundStatus.FAILED) {
				throw new ApiException(ApiErrorCode.GATEWAY_REFUND_NOT_ALLOWED,
						"Lệnh hoàn đang ở trạng thái " + refund.getStatus().displayName() + ", không gửi lại được",
						Map.of("status", refund.getStatus().name()));
			}
			if (refund.getReturnOrderId() != null) {
				ReturnOrder order = returnOrders.findForUpdate(refund.getReturnOrderId()).orElseThrow();
				if (order.getRefundStatus() != RefundStatus.PENDING) {
					throw new ApiException(ApiErrorCode.GATEWAY_REFUND_NOT_ALLOWED, "Đơn đã được hoàn tiền");
				}
			}
			refund.retry(refundOrderId(), LocalDateTime.now(clock));
			return null;
		});
		send(refundId, employeeId);
		return refunds.findById(refundId).orElseThrow().getStatus();
	}

	/**
	 * Hoàn qua cổng toàn bộ số còn lại của một giao dịch không thành hoá đơn (tiền tới muộn, sai số tiền, không tạo được
	 * hoá đơn).
	 */
	public GatewayRefundStatus refundUnbilled(String attemptId, String employeeId, String reason) {
		Long refundId = transactionRetry.execute(() -> {
			PaymentAttempt attempt = attempts.findForUpdate(attemptId)
					.orElseThrow(() -> new ApiException(ApiErrorCode.PAYMENT_ATTEMPT_NOT_FOUND));
			if (attempt.getOrderId() != null) {
				throw new ApiException(ApiErrorCode.GATEWAY_REFUND_NOT_ALLOWED,
						"Giao dịch đã thành hoá đơn " + attempt.getOrderId() + ": hoàn tiền qua đơn đổi trả");
			}
			if (!refundable(attempt) || attempt.getPaidAmount() == null) {
				throw new ApiException(ApiErrorCode.GATEWAY_REFUND_NOT_ALLOWED, attempt.getProvider().displayName()
						+ " không hoàn được qua cổng cho giao dịch này (cổng không có API hoàn tiền hoặc chưa có mã giao dịch"
						+ " của cổng): vui lòng chuyển khoản hoàn cho khách rồi đánh dấu đã xử lí");
			}
			double remaining = attempt.getPaidAmount() - refunds.committedOf(attemptId);
			if (remaining < 1) {
				throw new ApiException(ApiErrorCode.GATEWAY_REFUND_NOT_ALLOWED, "Giao dịch đã được hoàn hết");
			}
			GatewayRefund refund = new GatewayRefund(attempt, null, remaining, GatewayRefundStatus.PENDING,
					refundOrderId(), employee(employeeId), LocalDateTime.now(clock));
			entityManager.persist(refund);
			entityManager.flush();
			audit.record(attemptId, refund.getId(), attempt.getProvider(), "REFUND_REQUEST", "CREATED", null, null,
					reason, employeeId, null, null);
			return refund.getId();
		});
		send(refundId, employeeId);
		return refunds.findById(refundId).orElseThrow().getStatus();
	}

	/** Lệnh hoàn chưa rõ kết quả: hỏi cổng (tác vụ nền). */
	public void checkPending(Long refundId) {
		Prepared prepared = prepare(refundId);
		if (prepared.status() != GatewayRefundStatus.PENDING) {
			return;
		}
		PaymentGateway gateway = gateways.get(prepared.provider());
		if (gateway == null || !gateway.enabled()) {
			return;
		}
		RefundResult result;
		try {
			result = gateway.queryRefund(prepared.request(),
					audit.of(prepared.attemptId(), refundId, prepared.provider(), null));
		} catch (GatewayException e) {
			transactionRetry.execute(() -> {
				refunds.findForUpdate(refundId).orElseThrow().unknown(e.getMessage(), LocalDateTime.now(clock));
				return null;
			});
			return;
		}
		apply(refundId, result, null);
	}

	private record Prepared(PaymentProvider provider, String attemptId, RefundRequest request,
			GatewayRefundStatus status) {
	}

	private Prepared prepare(Long refundId) {
		return transactionRetry.execute(() -> {
			GatewayRefund refund = refunds.findById(refundId).orElseThrow();
			PaymentAttempt attempt = refund.getAttempt();
			return new Prepared(attempt.getProvider(), attempt.getAttemptId(), request(refund, attempt),
					refund.getStatus());
		});
	}

	private void send(Long refundId, String employeeId) {
		Prepared prepared = prepare(refundId);
		PaymentGateway gateway = gateways.requireEnabled(prepared.provider());
		RefundResult result;
		try {
			result = gateway.refund(prepared.request(),
					audit.of(prepared.attemptId(), refundId, prepared.provider(), employeeId));
		} catch (GatewayException e) {
			if (e.uncertain()) {
				// Không biết cổng đã hoàn chưa: không gửi lại, hỏi cổng sau.
				transactionRetry.execute(() -> {
					refunds.findForUpdate(refundId).orElseThrow()
							.unknown("Chưa rõ kết quả: " + e.getMessage(), LocalDateTime.now(clock));
					return null;
				});
				return;
			}
			result = new RefundResult(RefundState.FAILED, null, e.resultCode(), e.getMessage());
		}
		apply(refundId, result, employeeId);
	}

	private void apply(Long refundId, RefundResult result, String employeeId) {
		transactionRetry.execute(() -> {
			GatewayRefund refund = refunds.findForUpdate(refundId).orElseThrow();
			if (refund.getStatus() != GatewayRefundStatus.PENDING) {
				return null;
			}
			LocalDateTime now = LocalDateTime.now(clock);
			PaymentAttempt attempt = attempts.findForUpdate(refund.getAttempt().getAttemptId()).orElseThrow();
			switch (result.state()) {
			case SUCCEEDED -> {
				refund.succeeded(result.refundTransactionId(), result.message(), now);
				if (refund.getReturnOrderId() != null) {
					ReturnOrder order = returnOrders.findForUpdate(refund.getReturnOrderId()).orElseThrow();
					if (order.getRefundStatus() == RefundStatus.PENDING) {
						Employee by = refund.getCreatedBy() != null ? refund.getCreatedBy() : employee(employeeId);
						order.markRefunded(by, now, attempt.getProvider().displayName() + " "
								+ (result.refundTransactionId() == null ? refund.getProviderRefundId()
										: result.refundTransactionId()));
					}
					if (attempt.getIssue() == PaymentIssue.REFUND_FAILED && attempt.getResolvedAt() == null) {
						attempt.resolve(null, now, "Đã hoàn qua cổng khi gửi lại");
					}
				} else if (attempt.hasOpenIssue()
						&& refunds.committedOf(attempt.getAttemptId()) >= attempt.getPaidAmount() - 0.5) {
					attempt.resolve(refund.getCreatedBy(), now,
							"Đã hoàn " + PaymentFinalizer.money(refund.getAmount()) + " qua " + attempt.getProvider()
									.displayName() + " (" + result.refundTransactionId() + ")");
				}
			}
			case FAILED -> {
				refund.failed(result.message() + " (mã " + result.resultCode() + ")", now);
				attempt.flag(PaymentIssue.REFUND_FAILED, "Hoàn " + PaymentFinalizer.money(refund.getAmount()) + " qua "
						+ attempt.getProvider().displayName() + " lỗi: " + result.message()
						+ (refund.getReturnOrderId() == null ? "" : " (đơn đổi trả " + refund.getReturnOrderId() + ")"),
						now);
			}
			case PENDING -> refund.unknown(result.message(), now);
			}
			return null;
		});
	}

	/** Kế toán chuyển khoản tay khoản hoàn của đơn đổi trả có lệnh hoàn qua cổng bị lỗi. */
	public void markDoneManually(String returnOrderId, String reference) {
		refunds.findByReturnOrderId(returnOrderId).ifPresent(refund -> {
			if (refund.getStatus() == GatewayRefundStatus.PENDING || refund.getStatus() == GatewayRefundStatus.SUCCEEDED) {
				throw new ApiException(ApiErrorCode.REFUND_NOT_PENDING, refund.getStatus() == GatewayRefundStatus.PENDING
						? "Đơn " + returnOrderId + " đang được hoàn qua " + refund.getProvider().displayName()
								+ ", vui lòng chờ kết quả trước khi chuyển khoản tay"
						: "Đơn " + returnOrderId + " đã được hoàn qua " + refund.getProvider().displayName(),
						Map.of("returnOrderId", returnOrderId, "gatewayStatus", refund.getStatus().name()));
			}
			refund.doneManually("Kế toán chuyển khoản tay: " + reference, LocalDateTime.now(clock));
			PaymentAttempt attempt = refund.getAttempt();
			if (attempt.getIssue() == PaymentIssue.REFUND_FAILED && attempt.getResolvedAt() == null) {
				attempt.resolve(null, LocalDateTime.now(clock), "Kế toán đã chuyển khoản hoàn tay (" + reference + ")");
			}
		});
	}

	private static RefundRequest request(GatewayRefund refund, PaymentAttempt attempt) {
		return new RefundRequest(attempt.getAttemptId(), refund.getId(), refund.getProviderRefundId(),
				attempt.getProviderOrderId(), attempt.getProviderTransactionId(), Math.round(refund.getAmount()),
				refund.getReturnOrderId() == null ? "Hoan tien " + attempt.getAttemptId()
						: "Hoan tien don " + refund.getReturnOrderId());
	}

	/** Mã đơn hoàn gửi cổng: duy nhất (MoMo yêu cầu orderId mới cho mỗi lệnh hoàn). */
	private static String refundOrderId() {
		return "OBR" + (System.currentTimeMillis() * 1000 + ThreadLocalRandom.current().nextInt(1000));
	}

	private Employee employee(String employeeId) {
		return employeeId == null ? null : employees.findById(employeeId).orElse(null);
	}
}
