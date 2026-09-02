package com.omegabook.server.payments;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import com.omegabook.common.dto.sales.BillDto;
import com.omegabook.common.dto.sales.CheckoutRequest;
import com.omegabook.common.enums.PaymentAttemptStatus;
import com.omegabook.common.enums.PaymentIssue;
import com.omegabook.common.error.ApiErrorCode;
import com.omegabook.server.common.ApiException;
import com.omegabook.server.common.TransactionRetry;
import com.omegabook.server.config.OmegaProperties;
import com.omegabook.server.domain.PaymentAttempt;
import com.omegabook.server.payments.gateway.PaymentGateway.PaymentStatus;
import com.omegabook.server.payments.gateway.PaymentGateway.State;
import com.omegabook.server.repository.PaymentAttemptRepository;
import com.omegabook.server.sales.SalesService;

import tools.jackson.databind.json.JsonMapper;

/**
 * Chuyển trạng thái một lần thanh toán khi biết kết quả (cổng gọi về, server hỏi cổng, xác nhận tay). Mọi thay đổi
 * đều khoá dòng {@code PaymentAttempt}, nên cổng gọi về hai lần, gọi về cùng lúc với lần hỏi, hay gọi về sai thứ tự
 * cũng chỉ tạo tối đa một hoá đơn.
 * <p>
 * Hai bước, mỗi bước một transaction:
 * <ol>
 * <li>Ghi nhận tiền: {@code PENDING} → {@code PAID} (có số tiền, mã giao dịch của cổng). Tiền tới khi mã đã huỷ /
 * hết hạn, hoặc sai số tiền, hoặc tới thêm sau khi đã trả: ghi vấn đề để đối soát, không tạo hoá đơn.</li>
 * <li>Tạo hoá đơn từ giỏ hàng lúc tạo mã. Lỗi nghiệp vụ (hết hàng, giá đổi, ca đã kết, đơn tạm không còn): rollback
 * phần hoá đơn rồi ghi {@link PaymentIssue#ORDER_NOT_CREATED} / {@link PaymentIssue#ALREADY_COMPLETED} ở
 * transaction khác. Server dừng giữa hai bước: tác vụ nền làm tiếp ({@link PaymentAttemptRepository#findPaidWithoutBill}).</li>
 * </ol>
 */
@Component
public class PaymentFinalizer {

	private static final Logger log = LoggerFactory.getLogger(PaymentFinalizer.class);

	private final PaymentAttemptRepository attempts;
	private final SalesService salesService;
	private final TransactionRetry transactionRetry;
	private final PaymentAudit audit;
	private final JsonMapper json;
	private final Clock clock;
	private final Duration grace;

	public PaymentFinalizer(PaymentAttemptRepository attempts, SalesService salesService,
			TransactionRetry transactionRetry, PaymentAudit audit, JsonMapper json, Clock clock,
			OmegaProperties properties) {
		this.attempts = attempts;
		this.salesService = salesService;
		this.transactionRetry = transactionRetry;
		this.audit = audit;
		this.json = json;
		this.clock = clock;
		this.grace = properties.payments().closeGrace();
	}

	/** Số tiền gửi cổng (đồng, số nguyên). */
	static long gatewayAmount(PaymentAttempt attempt) {
		return Math.round(attempt.getAmount());
	}

	private static boolean sameAmount(PaymentAttempt attempt, double paid) {
		return Math.abs(paid - gatewayAmount(attempt)) < 0.5;
	}

	/**
	 * Cổng báo một khoản tiền tới.
	 *
	 * @param amount     số tiền
	 * @param cumulative {@code true}: {@code amount} là tổng đã nhận (kết quả hỏi trạng thái); {@code false}: số tiền
	 *                   của một giao dịch (lời gọi về)
	 * @param source     {@code WEBHOOK} hoặc {@code QUERY} (ghi nhật ký)
	 */
	public void paymentReceived(String attemptId, double amount, boolean cumulative, String transactionId,
			String payer, String source) {
		boolean needBill = transactionRetry.execute(() -> {
			PaymentAttempt attempt = lock(attemptId);
			LocalDateTime now = LocalDateTime.now(clock);
			return switch (attempt.getStatus()) {
			case PENDING -> {
				attempt.markPaid(amount, transactionId, payer, now);
				if (!sameAmount(attempt, amount)) {
					attempt.flag(PaymentIssue.AMOUNT_MISMATCH, "Cổng báo nhận " + money(amount) + ", mã QR là "
							+ money(gatewayAmount(attempt)) + ". Chưa tạo hoá đơn.", now);
					event(attempt, source, "AMOUNT_MISMATCH", "Sai số tiền: " + money(amount));
					yield false;
				}
				if (now.isAfter(attempt.getExpiresAt().plus(grace))) {
					attempt.flag(PaymentIssue.LATE_PAYMENT, "Tiền tới lúc " + now + ", sau khi mã đã hết hạn ("
							+ attempt.getExpiresAt() + "). Chưa tạo hoá đơn.", now);
					event(attempt, source, "LATE_PAYMENT", "Tiền tới sau khi mã hết hạn");
					yield false;
				}
				event(attempt, source, "PAID", "Đã nhận " + money(amount));
				yield true;
			}
			case CANCELLED, EXPIRED, FAILED -> {
				PaymentAttemptStatus before = attempt.getStatus();
				attempt.markPaid(amount, transactionId, payer, now);
				attempt.flag(PaymentIssue.LATE_PAYMENT, "Khách trả " + money(amount) + " khi mã đã "
						+ before.displayName().toLowerCase() + ". Chưa tạo hoá đơn: hoàn tiền cho khách hoặc xử lí tay.",
						now);
				event(attempt, source, "LATE_PAYMENT", "Tiền tới khi mã đã " + before.displayName().toLowerCase());
				yield false;
			}
			case PAID -> {
				if (attempt.getManualConfirmedAt() != null && attempt.getProviderTransactionId() == null) {
					// Cổng xác nhận khoản đã xác nhận tay (lần đầu cổng báo về khoản này).
					attempt.confirmByGateway(amount, transactionId == null ? "?" : transactionId, payer);
					attempt.checked(now);
					if (!sameAmount(attempt, amount)) {
						attempt.flag(PaymentIssue.AMOUNT_MISMATCH, "Đã xác nhận tay " + money(gatewayAmount(attempt))
								+ " nhưng cổng báo " + money(amount), now);
						event(attempt, source, "AMOUNT_MISMATCH", "Cổng báo khác số đã xác nhận tay");
					} else if (attempt.getIssue() == PaymentIssue.MANUAL_CONFIRMED && attempt.getResolvedAt() == null) {
						attempt.resolve(null, now, "Cổng " + attempt.getProvider().displayName()
								+ " đã xác nhận nhận tiền (" + money(amount) + ")");
						event(attempt, source, "GATEWAY_CONFIRMED", "Cổng xác nhận khoản đã xác nhận tay");
					} else {
						event(attempt, source, "GATEWAY_CONFIRMED", "Cổng xác nhận khoản đã xác nhận tay");
					}
					yield false;
				}
				double known = attempt.getPaidAmount() == null ? 0 : attempt.getPaidAmount();
				boolean duplicate = cumulative ? amount <= known + 0.5
						: transactionId != null && transactionId.equals(attempt.getProviderTransactionId());
				if (duplicate) {
					event(attempt, source, "DUPLICATE", "Đã ghi nhận trước đó");
					yield false;
				}
				double total = cumulative ? amount : known + amount;
				attempt.confirmByGateway(total, transactionId, payer);
				attempt.flag(PaymentIssue.AMOUNT_MISMATCH, "Khách trả thêm: tổng cổng báo " + money(total)
						+ ", mã QR là " + money(gatewayAmount(attempt)), now);
				event(attempt, source, "EXTRA_PAYMENT", "Tiền tới thêm sau khi đã thanh toán: " + money(amount));
				yield false;
			}
			};
		});
		if (needBill) {
			createBill(attemptId);
		}
	}

	/** Kết quả hỏi cổng (không phải tiền tới). */
	public void statusChecked(String attemptId, PaymentStatus status) {
		if (status.state() == State.PAID && status.paidAmount() != null) {
			paymentReceived(attemptId, status.paidAmount(), true, status.transactionId(), status.payer(), "QUERY");
			transactionRetry.execute(() -> {
				lock(attemptId).checked(LocalDateTime.now(clock));
				return null;
			});
			return;
		}
		transactionRetry.execute(() -> {
			PaymentAttempt attempt = lock(attemptId);
			LocalDateTime now = LocalDateTime.now(clock);
			attempt.checked(now);
			if (!attempt.isPending()) {
				return null;
			}
			switch (status.state()) {
			case CANCELLED -> {
				attempt.close(PaymentAttemptStatus.CANCELLED, now, "Cổng báo đã huỷ: " + status.message());
				event(attempt, "QUERY", "CANCELLED", status.message());
			}
			case EXPIRED -> {
				attempt.close(PaymentAttemptStatus.EXPIRED, now, null);
				event(attempt, "QUERY", "EXPIRED", "Cổng báo mã đã hết hạn");
			}
			case FAILED -> {
				attempt.close(PaymentAttemptStatus.FAILED, now, "Cổng báo lỗi: " + status.message());
				event(attempt, "QUERY", "FAILED", status.message());
			}
			case PENDING, NOT_FOUND, PAID -> {
				if (now.isAfter(attempt.getExpiresAt())) {
					attempt.close(PaymentAttemptStatus.EXPIRED, now, null);
					event(attempt, "QUERY", "EXPIRED", "Mã hết hạn, khách chưa thanh toán");
				}
			}
			}
			return null;
		});
	}

	/** Mã quá hạn mà không hỏi được cổng: hết hạn (tiền tới sau đó vào đối soát). */
	public void expireIfDue(String attemptId) {
		transactionRetry.execute(() -> {
			PaymentAttempt attempt = lock(attemptId);
			LocalDateTime now = LocalDateTime.now(clock);
			if (attempt.isPending() && now.isAfter(attempt.getExpiresAt())) {
				attempt.close(PaymentAttemptStatus.EXPIRED, now, null);
				event(attempt, "EXPIRE", "EXPIRED", "Mã hết hạn");
			}
			return null;
		});
	}

	/**
	 * Tạo hoá đơn cho lần thanh toán đã nhận đủ tiền mà chưa có hoá đơn (kể cả xác nhận tay). Chạy lại nhiều lần vẫn
	 * chỉ tạo một hoá đơn.
	 */
	public void createBill(String attemptId) {
		BillDto bill;
		try {
			bill = transactionRetry.execute(() -> {
				PaymentAttempt attempt = lock(attemptId);
				if (!needsBill(attempt)) {
					return null;
				}
				CheckoutRequest request = json.readValue(attempt.getCheckoutRequest(), CheckoutRequest.class);
				BillDto created = salesService.sellPaidByGateway(attempt.getEmployee(),
						attempt.getCashSession().getSessionId(), request, attempt.getProvider().method(),
						attempt.getAmount());
				attempt.attachBill(created.orderId());
				return created;
			});
		} catch (RuntimeException e) {
			flagNotCreated(attemptId, e);
			return;
		}
		if (bill != null) {
			PaymentAttempt attempt = attempts.findById(attemptId).orElseThrow();
			event(attempt, "BILL", "OK", "Đã tạo hoá đơn " + bill.orderId());
		}
	}

	static boolean needsBill(PaymentAttempt attempt) {
		return attempt.getStatus() == PaymentAttemptStatus.PAID && attempt.getOrderId() == null
				&& (attempt.getIssue() == null || attempt.getIssue() == PaymentIssue.MANUAL_CONFIRMED);
	}

	private void flagNotCreated(String attemptId, RuntimeException cause) {
		String reason;
		PaymentIssue issue = PaymentIssue.ORDER_NOT_CREATED;
		if (cause instanceof ApiException api) {
			reason = api.getMessage() == null ? api.getCode().defaultMessage() : api.getMessage();
			if (api.getCode() == ApiErrorCode.DRAFT_NOT_FOUND) {
				issue = PaymentIssue.ALREADY_COMPLETED;
				reason = "Đơn tạm không còn (đã thanh toán cách khác hoặc đã xoá)";
			} else if (api.getCode() == ApiErrorCode.CASH_SESSION_NOT_OPEN || api.getCode() == ApiErrorCode.CASH_SESSION_REQUIRED) {
				reason = "Ca thu ngân lúc tạo mã đã kết";
			}
		} else {
			log.error("Không tạo được hoá đơn cho lần thanh toán {}", attemptId, cause);
			reason = "Lỗi máy chủ khi tạo hoá đơn";
		}
		PaymentIssue finalIssue = issue;
		String detail = "Đã nhận tiền nhưng chưa tạo được hoá đơn: " + reason;
		transactionRetry.execute(() -> {
			PaymentAttempt attempt = lock(attemptId);
			if (attempt.getOrderId() == null) {
				attempt.flag(finalIssue, detail, LocalDateTime.now(clock));
				event(attempt, "BILL", finalIssue.name(), detail);
			}
			return null;
		});
	}

	private PaymentAttempt lock(String attemptId) {
		return attempts.findForUpdate(attemptId)
				.orElseThrow(() -> new ApiException(ApiErrorCode.PAYMENT_ATTEMPT_NOT_FOUND));
	}

	private void event(PaymentAttempt attempt, String kind, String outcome, String message) {
		audit.record(attempt.getAttemptId(), null, attempt.getProvider(), kind, outcome, null, null, message, null,
				null, null);
	}

	static String money(double amount) {
		return String.format(java.util.Locale.ROOT, "%,.0fđ", amount).replace(',', '.');
	}
}
