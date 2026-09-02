package com.omegabook.server.payments;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.omegabook.common.dto.common.PageResponse;
import com.omegabook.common.dto.payment.GatewayRefundDto;
import com.omegabook.common.dto.payment.PaymentEventDto;
import com.omegabook.common.dto.payment.PaymentTransactionDetailDto;
import com.omegabook.common.dto.payment.PaymentTransactionDto;
import com.omegabook.common.enums.GatewayRefundStatus;
import com.omegabook.common.enums.PaymentAttemptStatus;
import com.omegabook.common.enums.PaymentProvider;
import com.omegabook.common.enums.Permission;
import com.omegabook.common.error.ApiErrorCode;
import com.omegabook.server.access.AccessService;
import com.omegabook.server.access.StoreScope;
import com.omegabook.server.auth.CurrentEmployee;
import com.omegabook.server.common.ApiException;
import com.omegabook.server.common.FieldErrors;
import com.omegabook.server.common.Paging;
import com.omegabook.server.common.TransactionRetry;
import com.omegabook.server.domain.Employee;
import com.omegabook.server.domain.GatewayRefund;
import com.omegabook.server.domain.PaymentAttempt;
import com.omegabook.server.domain.PaymentEvent;
import com.omegabook.server.inventory.StoreContext;
import com.omegabook.server.repository.EmployeeRepository;
import com.omegabook.server.repository.GatewayRefundRepository;
import com.omegabook.server.repository.PaymentAttemptRepository;
import com.omegabook.server.repository.PaymentEventRepository;

import jakarta.persistence.criteria.JoinType;
import jakarta.persistence.criteria.Predicate;

/**
 * Màn hình Đối soát thanh toán (quyền {@link Permission#PAYMENT_RECONCILE} tại cửa hàng của giao dịch): danh sách giao
 * dịch cổng, vấn đề cần xử lí, nhật ký, hoàn tiền giao dịch lệch qua cổng, đánh dấu đã xử lí.
 */
@Service
public class PaymentReconciliationService {

	private final PaymentAttemptRepository attempts;
	private final PaymentEventRepository events;
	private final GatewayRefundRepository refunds;
	private final EmployeeRepository employees;
	private final AccessService accessService;
	private final StoreContext storeContext;
	private final PaymentAttemptService attemptService;
	private final PaymentFinalizer finalizer;
	private final GatewayRefundService refundService;
	private final PaymentAudit audit;
	private final TransactionRetry transactionRetry;
	private final Clock clock;

	public PaymentReconciliationService(PaymentAttemptRepository attempts, PaymentEventRepository events,
			GatewayRefundRepository refunds, EmployeeRepository employees, AccessService accessService,
			StoreContext storeContext, PaymentAttemptService attemptService, PaymentFinalizer finalizer,
			GatewayRefundService refundService, PaymentAudit audit, TransactionRetry transactionRetry, Clock clock) {
		this.attempts = attempts;
		this.events = events;
		this.refunds = refunds;
		this.employees = employees;
		this.accessService = accessService;
		this.storeContext = storeContext;
		this.attemptService = attemptService;
		this.finalizer = finalizer;
		this.refundService = refundService;
		this.audit = audit;
		this.transactionRetry = transactionRetry;
		this.clock = clock;
	}

	/**
	 * @param issuesOnly chỉ giao dịch có vấn đề chưa xử lí
	 * @param from       từ ngày tạo mã (gồm)
	 * @param to         tới ngày tạo mã (gồm)
	 */
	@Transactional(readOnly = true)
	public PageResponse<PaymentTransactionDto> search(CurrentEmployee current, String storeId,
			PaymentProvider provider, PaymentAttemptStatus status, boolean issuesOnly, LocalDate from, LocalDate to,
			int page, int size) {
		if (from != null && to != null && from.isAfter(to)) {
			throw FieldErrors.invalid("from", "Ngày bắt đầu phải trước hoặc bằng ngày kết thúc");
		}
		StoreScope scope = accessService.listScope(current, Permission.PAYMENT_RECONCILE, storeId);
		Specification<PaymentAttempt> spec = (root, query, cb) -> {
			boolean counting = query.getResultType() == Long.class || query.getResultType() == long.class;
			if (!counting) {
				root.fetch("store", JoinType.INNER);
				root.fetch("employee", JoinType.INNER);
				root.fetch("resolvedBy", JoinType.LEFT);
				root.fetch("manualConfirmedBy", JoinType.LEFT);
			}
			List<Predicate> predicates = new ArrayList<>();
			scope.restrict(predicates, cb, root.get("store").get("storeId"));
			if (provider != null) {
				predicates.add(cb.equal(root.get("provider"), provider));
			}
			if (status != null) {
				predicates.add(cb.equal(root.get("status"), status));
			}
			if (issuesOnly) {
				predicates.add(cb.isNotNull(root.get("issue")));
				predicates.add(cb.isNull(root.get("resolvedAt")));
			}
			if (from != null) {
				predicates.add(cb.greaterThanOrEqualTo(root.get("createdAt"), from.atStartOfDay()));
			}
			if (to != null) {
				predicates.add(cb.lessThan(root.get("createdAt"), to.plusDays(1).atStartOfDay()));
			}
			return cb.and(predicates.toArray(Predicate[]::new));
		};
		var pageable = Paging.of(page, size, Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("attemptId")));
		return Paging.toResponse(attempts.findAll(spec, pageable), this::toDtos);
	}

	@Transactional(readOnly = true)
	public PaymentTransactionDetailDto detail(CurrentEmployee current, String attemptId) {
		PaymentAttempt attempt = find(current, attemptId);
		Map<String, String> names = new HashMap<>();
		List<PaymentEventDto> eventDtos = new ArrayList<>();
		for (PaymentEvent event : events.findOfAttempt(attempt.getAttemptId())) {
			String name = event.getEmployeeId() == null ? null
					: names.computeIfAbsent(event.getEmployeeId(),
							id -> employees.findById(id).map(Employee::getName).orElse(id));
			eventDtos.add(new PaymentEventDto(event.getId(), event.getAt(), event.getKind(), event.getOutcome(),
					event.getHttpStatus(), event.getResultCode(), event.getMessage(), name, event.getPayload()));
		}
		List<GatewayRefundDto> refundDtos = refunds.findOfAttempt(attempt.getAttemptId()).stream()
				.map(PaymentReconciliationService::toDto).toList();
		return new PaymentTransactionDetailDto(toDtos(List.of(attempt)).get(0), eventDtos, refundDtos);
	}

	/** Đánh dấu đã xử lí vấn đề (ví dụ đã chuyển khoản trả khách, đã tạo hoá đơn tay). */
	public PaymentTransactionDetailDto resolve(CurrentEmployee current, String attemptId, String note) {
		PaymentAttempt found = find(current, attemptId);
		transactionRetry.execute(() -> {
			PaymentAttempt attempt = attempts.findForUpdate(found.getAttemptId()).orElseThrow();
			if (!attempt.hasOpenIssue()) {
				throw new ApiException(ApiErrorCode.INVALID_DOCUMENT_STATUS,
						"Giao dịch " + attempt.getAttemptId() + " không có vấn đề cần xử lí");
			}
			attempt.resolve(storeContext.employee(current), LocalDateTime.now(clock), note.trim());
			return null;
		});
		audit.record(found.getAttemptId(), null, found.getProvider(), "RESOLVE", "RESOLVED", null, null, note.trim(),
				current.employeeId(), null, null);
		return transactionRetry.execute(() -> detail(current, attemptId));
	}

	/** Hỏi lại cổng ngay (cả mã đã huỷ, hết hạn), làm tiếp việc tạo hoá đơn còn dở. */
	public PaymentTransactionDetailDto recheck(CurrentEmployee current, String attemptId) {
		PaymentAttempt attempt = find(current, attemptId);
		attemptService.refresh(attempt, true);
		finalizer.createBill(attempt.getAttemptId());
		return transactionRetry.execute(() -> detail(current, attemptId));
	}

	/** Hoàn qua cổng số còn lại của giao dịch không thành hoá đơn. */
	public PaymentTransactionDetailDto refund(CurrentEmployee current, String attemptId, String reason) {
		PaymentAttempt attempt = find(current, attemptId);
		refundService.refundUnbilled(attempt.getAttemptId(), current.employeeId(), reason.trim());
		return transactionRetry.execute(() -> detail(current, attemptId));
	}

	private PaymentAttempt find(CurrentEmployee current, String attemptId) {
		String id = attemptId == null ? "" : attemptId.trim().toUpperCase();
		PaymentAttempt attempt = attempts.findById(id).orElseThrow(() -> new ApiException(
				ApiErrorCode.PAYMENT_ATTEMPT_NOT_FOUND, "Không tìm thấy giao dịch " + id, Map.of("attemptId", id)));
		accessService.requireAt(current, Permission.PAYMENT_RECONCILE, attempt.getStore().getStoreId());
		return attempt;
	}

	private List<PaymentTransactionDto> toDtos(List<PaymentAttempt> list) {
		List<PaymentTransactionDto> result = new ArrayList<>();
		for (PaymentAttempt a : list) {
			double refunded = refunds.findOfAttempt(a.getAttemptId()).stream()
					.filter(r -> r.getStatus() == GatewayRefundStatus.SUCCEEDED).mapToDouble(GatewayRefund::getAmount)
					.sum();
			result.add(new PaymentTransactionDto(a.getAttemptId(), a.getProvider(), a.getStatus(), a.getAmount(),
					a.getPaidAmount(), a.getProviderOrderId(), a.getProviderTransactionId(), a.getStore().getStoreId(),
					a.getStore().getName(), a.getRegister().getRegisterId(), a.getEmployee().getEmployeeId(),
					a.getEmployee().getName(), a.getCreatedAt(), a.getExpiresAt(), a.getPaidAt(), a.getOrderId(),
					a.getDraftId(), a.getIssue(), a.getIssueDetail(), a.getResolvedAt(),
					a.getResolvedBy() == null ? (a.getResolvedAt() == null ? null : "Hệ thống")
							: a.getResolvedBy().getName(),
					a.getResolutionNote(), a.getManualConfirmedBy() == null ? null : a.getManualConfirmedBy().getName(),
					a.getManualNote(), a.getPayer(), refunded, a.isSandbox()));
		}
		return result;
	}

	private static GatewayRefundDto toDto(GatewayRefund refund) {
		return new GatewayRefundDto(refund.getId(), refund.getAttempt().getAttemptId(), refund.getReturnOrderId(),
				refund.getProvider(), refund.getAmount(), refund.getStatus(), refund.getProviderRefundId(),
				refund.getMessage(), refund.getCreatedAt(), refund.getCompletedAt(),
				refund.getCreatedBy() == null ? null : refund.getCreatedBy().getName());
	}
}
