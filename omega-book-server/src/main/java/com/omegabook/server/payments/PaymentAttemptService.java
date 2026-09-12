package com.omegabook.server.payments;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import com.omegabook.common.api.ApiPaths;
import com.omegabook.common.dto.payment.CancelPaymentRequest;
import com.omegabook.common.dto.payment.ManualConfirmRequest;
import com.omegabook.common.dto.payment.PaymentAttemptDto;
import com.omegabook.common.dto.payment.PaymentProviderDto;
import com.omegabook.common.dto.sales.BillDto;
import com.omegabook.common.dto.sales.CheckoutRequest;
import com.omegabook.common.enums.PaymentAttemptStatus;
import com.omegabook.common.enums.PaymentIssue;
import com.omegabook.common.enums.PaymentProvider;
import com.omegabook.common.enums.Permission;
import com.omegabook.common.error.ApiErrorCode;
import com.omegabook.server.access.AccessService;
import com.omegabook.server.auth.CurrentEmployee;
import com.omegabook.server.cash.CashConfirmations;
import com.omegabook.server.cash.CashSessionService;
import com.omegabook.server.common.ApiException;
import com.omegabook.server.common.DocumentIds;
import com.omegabook.server.common.Texts;
import com.omegabook.server.common.TransactionRetry;
import com.omegabook.server.config.OmegaProperties;
import com.omegabook.server.devices.WebDevice;
import com.omegabook.server.domain.CashSession;
import com.omegabook.server.domain.Employee;
import com.omegabook.server.domain.PaymentAttempt;
import com.omegabook.server.domain.Store;
import com.omegabook.server.inventory.StoreContext;
import com.omegabook.server.orders.BillService;
import com.omegabook.server.payments.gateway.GatewayException;
import com.omegabook.server.payments.gateway.PaymentGateway;
import com.omegabook.server.payments.gateway.PaymentGateway.CreatePayment;
import com.omegabook.server.payments.gateway.PaymentGateway.CreatedPayment;
import com.omegabook.server.payments.gateway.PaymentGateway.PaymentRef;
import com.omegabook.server.payments.gateway.PaymentGateway.PaymentStatus;
import com.omegabook.server.repository.PaymentAttemptRepository;
import com.omegabook.server.sales.SalesService;

import jakarta.persistence.EntityManager;
import tools.jackson.databind.json.JsonMapper;

/**
 * Thanh toán qua cổng tại quầy: tạo mã QR, máy quầy hỏi trạng thái (server hỏi cổng khi cần, nên chạy được cả khi
 * cổng không gọi về được máy chủ), huỷ, xác nhận tay.
 * <p>
 * Mỗi quầy chỉ có một mã đang chờ: tạo mã mới thì mã cũ bị huỷ (khách trả mã cũ thì tiền vào đối soát). Đang có mã chờ
 * thì không thu tiền mặt / ATM, không sửa / xoá đơn tạm của mã, không kết ca.
 */
@Service
public class PaymentAttemptService {

	private final PaymentGateways gateways;
	private final PaymentAttemptRepository attempts;
	private final PaymentFinalizer finalizer;
	private final PaymentAudit audit;
	private final SalesService salesService;
	private final CashSessionService cashSessionService;
	private final StoreContext storeContext;
	private final AccessService accessService;
	private final CashConfirmations confirmations;
	private final BillService billService;
	private final DocumentIds documentIds;
	private final TransactionRetry transactionRetry;
	private final EntityManager entityManager;
	private final JsonMapper json;
	private final Clock clock;
	private final OmegaProperties.Payments settings;
	private final int serverPort;
	private final Set<String> querying = ConcurrentHashMap.newKeySet();

	public PaymentAttemptService(PaymentGateways gateways, PaymentAttemptRepository attempts,
			PaymentFinalizer finalizer, PaymentAudit audit, SalesService salesService,
			CashSessionService cashSessionService, StoreContext storeContext, AccessService accessService,
			CashConfirmations confirmations, BillService billService, DocumentIds documentIds,
			TransactionRetry transactionRetry, EntityManager entityManager, JsonMapper json, Clock clock,
			OmegaProperties properties, @Value("${server.port:8080}") int serverPort) {
		this.gateways = gateways;
		this.attempts = attempts;
		this.finalizer = finalizer;
		this.audit = audit;
		this.salesService = salesService;
		this.cashSessionService = cashSessionService;
		this.storeContext = storeContext;
		this.accessService = accessService;
		this.confirmations = confirmations;
		this.billService = billService;
		this.documentIds = documentIds;
		this.transactionRetry = transactionRetry;
		this.entityManager = entityManager;
		this.json = json;
		this.clock = clock;
		this.settings = properties.payments();
		this.serverPort = serverPort;
	}

	// ---------------------------------------------------------------- cổng

	public List<PaymentProviderDto> providers() {
		List<PaymentProviderDto> result = new ArrayList<>();
		for (PaymentProvider provider : PaymentProvider.values()) {
			PaymentGateway gateway = gateways.get(provider);
			boolean enabled = gateway != null && gateway.enabled();
			result.add(new PaymentProviderDto(provider, provider.method(), provider.method().displayName(), enabled,
					enabled && gateway.sandbox(), gateway != null && gateway.supportsRefund(),
					(int) settings.expiry().toSeconds()));
		}
		return result;
	}

	// ---------------------------------------------------------------- tạo mã

	public PaymentAttemptDto start(CurrentEmployee current, CheckoutRequest request) {
		return start(current, request, WebDevice.NOT_WEB);
	}

	/** Tạo mã; từ bản web mã thuộc ca của quầy của máy ({@link WebDevice#paymentRegister}). */
	public PaymentAttemptDto start(CurrentEmployee current, CheckoutRequest request, WebDevice device) {
		PaymentProvider provider = request.paymentMethod().provider();
		if (provider == null) {
			throw new ApiException(ApiErrorCode.PAYMENT_METHOD_NOT_SUPPORTED,
					"Chỉ tạo mã QR cho thanh toán qua cổng (PayOS, MoMo)");
		}
		PaymentGateway gateway = gateways.requireEnabled(provider);
		List<String> replaced = new ArrayList<>();
		PaymentAttempt created = transactionRetry.execute(() -> {
			replaced.clear();
			Employee employee = storeContext.employee(current);
			Store store = storeContext.operatingStoreOf(employee);
			// Chưa mở ca thì không tạo mã (tiền phải vào một ca). Ca bị khoá tới hết transaction.
			CashSession session = cashSessionService.sessionForPayment(store, request.registerId(), device);
			double amount = salesService.gatewayAmount(current, store, request);
			if (Math.round(amount) <= 0) {
				throw new ApiException(ApiErrorCode.PAYMENT_METHOD_NOT_SUPPORTED,
						"Đơn 0đ không cần thanh toán qua cổng, vui lòng chọn tiền mặt");
			}
			LocalDateTime now = LocalDateTime.now(clock);
			// Mã cũ của quầy, của đơn tạm: huỷ (một quầy chỉ một mã chờ).
			List<String> previous = new ArrayList<>(
					attempts.findPendingIdsAtRegister(session.getRegister().getRegisterId()));
			String draftId = blankToNull(request.draftId());
			if (draftId != null) {
				previous.addAll(attempts.findPendingIdsOfDraft(draftId));
			}
			for (String id : previous) {
				PaymentAttempt old = attempts.findForUpdate(id).orElseThrow();
				if (old.isPending()) {
					old.close(PaymentAttemptStatus.CANCELLED, now, "Đã tạo mã mới");
					replaced.add(id);
				}
			}
			String attemptId = documentIds.next(DocumentIds.Type.PAYMENT_ATTEMPT, now);
			long orderCode = orderCode(now);
			String providerOrderId = provider == PaymentProvider.PAYOS ? Long.toString(orderCode) : "OB" + orderCode;
			CheckoutRequest snapshot = new CheckoutRequest(request.customerId(), request.items(),
					request.promotionId(), request.paymentMethod(), null, draftId,
					session.getRegister().getRegisterId(),
					request.voucherCode() == null || request.voucherCode().isBlank() ? null : request.voucherCode().trim());
			PaymentAttempt attempt = PaymentAttempt.pending(attemptId, provider, orderCode, providerOrderId, amount,
					description(attemptId), gateway.sandbox(), session, employee, draftId,
					json.writeValueAsString(snapshot), now, now.plus(settings.expiry()));
			entityManager.persist(attempt);
			entityManager.flush();
			return attempt;
		});
		for (String id : replaced) {
			cancelAtGateway(id, "Da tao ma moi", current.employeeId());
		}

		String attemptId = created.getAttemptId();
		CreatePayment command = new CreatePayment(attemptId, created.getOrderCode(), created.getProviderOrderId(),
				PaymentFinalizer.gatewayAmount(created), created.getDescription(),
				created.getExpiresAt().atZone(clock.getZone()).toInstant(), notifyUrl(provider), returnUrl());
		CreatedPayment link;
		try {
			link = gateway.create(command, audit.of(attemptId, null, provider, current.employeeId()));
		} catch (GatewayException e) {
			transactionRetry.execute(() -> {
				PaymentAttempt attempt = attempts.findForUpdate(attemptId).orElseThrow();
				if (attempt.isPending()) {
					attempt.close(PaymentAttemptStatus.FAILED, LocalDateTime.now(clock), e.getMessage());
				}
				return null;
			});
			throw new ApiException(ApiErrorCode.PAYMENT_GATEWAY_ERROR, e.getMessage(),
					Map.of("provider", provider.name(), "attemptId", attemptId));
		}
		boolean stillPending = transactionRetry.execute(() -> {
			PaymentAttempt attempt = attempts.findForUpdate(attemptId).orElseThrow();
			attempt.linkCreated(link.providerRef(), link.qrCode(), link.checkoutUrl(), link.deeplink());
			return attempt.isPending();
		});
		if (!stillPending) {
			// Bị huỷ trong lúc chờ cổng tạo mã (thu ngân bấm huỷ, quầy tạo mã khác).
			cancelAtGateway(attemptId, "Da huy", current.employeeId());
		}
		return get(current, attemptId, false, WebDevice.NOT_WEB);
	}

	/** Mã đơn gửi payOS: số nguyên duy nhất, không đoán được thứ tự (≤ 2^53 như payOS yêu cầu). */
	private static long orderCode(LocalDateTime now) {
		long millis = now.atZone(ZoneId.of("UTC")).toInstant().toEpochMilli();
		return millis * 1000 + ThreadLocalRandom.current().nextInt(1000);
	}

	/** Nội dung chuyển khoản: ngắn (payOS giới hạn 25 kí tự), không dấu. */
	private static String description(String attemptId) {
		return "OB " + attemptId;
	}

	private String baseUrl() {
		String base = settings.publicBaseUrl();
		if (base == null || base.isBlank()) {
			return "http://localhost:" + serverPort;
		}
		return base.endsWith("/") ? base.substring(0, base.length() - 1) : base;
	}

	private String notifyUrl(PaymentProvider provider) {
		if (settings.publicBaseUrl() == null || settings.publicBaseUrl().isBlank()) {
			return null;
		}
		return baseUrl() + (provider == PaymentProvider.PAYOS ? ApiPaths.PAYMENT_WEBHOOK_PAYOS
				: ApiPaths.PAYMENT_WEBHOOK_MOMO);
	}

	private String returnUrl() {
		return baseUrl() + ApiPaths.PAYMENT_RETURN;
	}

	// ---------------------------------------------------------------- trạng thái

	/**
	 * Trạng thái hiện tại; mã còn chờ thì server hỏi cổng (tối đa mỗi {@code poll-interval} một lần), quá hạn thì hết
	 * hạn.
	 */
	public PaymentAttemptDto get(CurrentEmployee current, String attemptId) {
		return get(current, attemptId, WebDevice.NOT_WEB);
	}

	/** Như {@link #get(CurrentEmployee, String)}; thu ngân trên web chỉ xem được mã của quầy của máy mình. */
	public PaymentAttemptDto get(CurrentEmployee current, String attemptId, WebDevice device) {
		return get(current, attemptId, true, device);
	}

	private PaymentAttemptDto get(CurrentEmployee current, String attemptId, boolean refresh, WebDevice device) {
		PaymentAttempt attempt = find(attemptId);
		requireAccess(current, attempt, device);
		if (refresh) {
			refresh(attempt, false);
			attempt = find(attemptId);
		}
		return toDto(attempt);
	}

	/**
	 * Hỏi cổng trạng thái của một mã (còn chờ, mới huỷ / hết hạn, hoặc xác nhận tay chưa có xác nhận của cổng).
	 *
	 * @param force bỏ qua giới hạn tần suất (tác vụ nền, đối soát bấm "Hỏi lại cổng")
	 */
	void refresh(PaymentAttempt attempt, boolean force) {
		LocalDateTime now = LocalDateTime.now(clock);
		if (!force && attempt.getLastCheckedAt() != null
				&& attempt.getLastCheckedAt().plus(settings.pollInterval()).isAfter(now)) {
			return;
		}
		if (!force && !attempt.isPending()) {
			return;
		}
		PaymentGateway gateway = gateways.get(attempt.getProvider());
		if (gateway == null || !gateway.enabled()) {
			// Cổng đã tắt: chỉ xét hết hạn.
			if (attempt.isPending()) {
				finalizer.expireIfDue(attempt.getAttemptId());
			}
			return;
		}
		if (!querying.add(attempt.getAttemptId())) {
			return;
		}
		try {
			PaymentStatus status = gateway.query(ref(attempt),
					audit.of(attempt.getAttemptId(), null, attempt.getProvider(), null));
			finalizer.statusChecked(attempt.getAttemptId(), status);
		} catch (GatewayException e) {
			transactionRetry.execute(() -> {
				attempts.findForUpdate(attempt.getAttemptId()).orElseThrow().checked(LocalDateTime.now(clock));
				return null;
			});
			if (attempt.isPending() && now.isAfter(attempt.getExpiresAt().plus(settings.closeGrace()))) {
				// Quá hạn lâu mà vẫn không hỏi được cổng: hết hạn; tiền tới sau đó vào đối soát.
				finalizer.expireIfDue(attempt.getAttemptId());
			}
		} finally {
			querying.remove(attempt.getAttemptId());
		}
	}

	static PaymentRef ref(PaymentAttempt attempt) {
		return new PaymentRef(attempt.getAttemptId(), attempt.getOrderCode(), attempt.getProviderOrderId(),
				attempt.getProviderRef());
	}

	// ---------------------------------------------------------------- huỷ

	public PaymentAttemptDto cancel(CurrentEmployee current, String attemptId, CancelPaymentRequest request) {
		return cancel(current, attemptId, request, WebDevice.NOT_WEB);
	}

	public PaymentAttemptDto cancel(CurrentEmployee current, String attemptId, CancelPaymentRequest request,
			WebDevice device) {
		PaymentAttempt found = find(attemptId);
		requireAccess(current, found, device);
		String reason = request == null || request.reason() == null || request.reason().isBlank() ? "Huỷ tại quầy"
				: request.reason().trim();
		boolean cancelled = transactionRetry.execute(() -> {
			PaymentAttempt attempt = attempts.findForUpdate(found.getAttemptId()).orElseThrow();
			if (!attempt.isPending()) {
				return false;
			}
			attempt.close(PaymentAttemptStatus.CANCELLED, LocalDateTime.now(clock), reason);
			return true;
		});
		if (!cancelled) {
			PaymentAttempt attempt = find(attemptId);
			if (attempt.getStatus() == PaymentAttemptStatus.PAID) {
				// Tiền đã về trước khi huỷ: máy quầy hiện hoá đơn thay vì huỷ.
				return toDto(attempt);
			}
			throw notPending(attempt);
		}
		audit.record(found.getAttemptId(), null, found.getProvider(), "CANCEL_LOCAL", "CANCELLED", null, null, reason,
				current.employeeId(), null, null);
		cancelAtGateway(found.getAttemptId(), "Huy tai quay", current.employeeId());
		// Hỏi lại một lần: khách có thể đã trả ngay trước khi huỷ.
		refresh(find(attemptId), true);
		return toDto(find(attemptId));
	}

	private void cancelAtGateway(String attemptId, String reason, String employeeId) {
		PaymentAttempt attempt = find(attemptId);
		PaymentGateway gateway = gateways.get(attempt.getProvider());
		if (gateway == null || !gateway.enabled() || attempt.getProviderRef() == null && attempt.getQrCode() == null) {
			return;
		}
		try {
			gateway.cancel(ref(attempt), reason, audit.of(attemptId, null, attempt.getProvider(), employeeId));
		} catch (GatewayException e) {
			// Đã ghi nhật ký; mã ở cổng tự hết hạn, khách trả muộn thì vào đối soát.
		}
	}

	// ---------------------------------------------------------------- xác nhận tay

	/**
	 * Xác nhận tay "đã nhận tiền" khi cổng báo chậm: tạo hoá đơn ngay, ghi vấn đề {@code MANUAL_CONFIRMED} cho tới khi
	 * cổng xác nhận (tác vụ nền tự xoá vấn đề khi cổng báo đúng số tiền).
	 */
	public PaymentAttemptDto manualConfirm(CurrentEmployee current, String attemptId, ManualConfirmRequest request) {
		return manualConfirm(current, attemptId, request, WebDevice.NOT_WEB);
	}

	public PaymentAttemptDto manualConfirm(CurrentEmployee current, String attemptId, ManualConfirmRequest request,
			WebDevice device) {
		PaymentAttempt found = find(attemptId);
		requireAccess(current, found, device);
		// Hỏi cổng trước: thường tiền đã về, không cần xác nhận tay.
		refresh(found, true);
		PaymentAttempt latest = find(attemptId);
		if (latest.getStatus() == PaymentAttemptStatus.PAID) {
			return toDto(latest);
		}
		Employee confirmer = transactionRetry.execute(() -> {
			PaymentAttempt attempt = attempts.findForUpdate(attemptId).orElseThrow();
			Store store = attempt.getStore();
			Employee actor = storeContext.employee(current);
			Employee by;
			if (accessService.canAt(current, Permission.PAYMENT_MANUAL_CONFIRM, store.getStoreId())) {
				by = actor;
			} else if (request.approver() != null) {
				by = confirmations.confirm(request.approver(), store, actor.getEmployeeId(),
						Permission.PAYMENT_MANUAL_CONFIRM, "Người xác nhận");
			} else {
				throw AccessService.denied(Permission.PAYMENT_MANUAL_CONFIRM, store.getStoreId());
			}
			if (!attempt.isPending() && attempt.getStatus() != PaymentAttemptStatus.EXPIRED) {
				throw notPending(attempt);
			}
			LocalDateTime now = LocalDateTime.now(clock);
			String note = request.note().trim()
					+ (request.reference() == null || request.reference().isBlank() ? ""
							: " (mã GD: " + request.reference().trim() + ")")
					+ (by == actor ? "" : " - người xác nhận: " + by.getEmployeeId() + ", thu ngân: " + actor.getEmployeeId());
			attempt.markPaid(PaymentFinalizer.gatewayAmount(attempt), null, null, now);
			attempt.manualConfirm(by, now, note);
			attempt.flag(PaymentIssue.MANUAL_CONFIRMED, "Xác nhận tay bởi " + by.getName() + ": " + note, now);
			return by;
		});
		audit.record(attemptId, null, found.getProvider(), "MANUAL_CONFIRM", "CONFIRMED", null, null,
				request.note().trim(), confirmer.getEmployeeId(), null, null);
		finalizer.createBill(attemptId);
		return toDto(find(attemptId));
	}

	// ---------------------------------------------------------------- tiện ích

	private PaymentAttempt find(String attemptId) {
		String id = attemptId == null ? "" : attemptId.trim().toUpperCase();
		return attempts.findById(id).orElseThrow(() -> new ApiException(ApiErrorCode.PAYMENT_ATTEMPT_NOT_FOUND,
				"Không tìm thấy giao dịch thanh toán " + id, Map.of("attemptId", id)));
	}

	/**
	 * Thu ngân cùng cửa hàng với mã, hoặc người đối soát của cửa hàng. Thu ngân trên web còn phải ở máy của quầy tạo
	 * mã (không hỏi, huỷ, xác nhận tay mã của quầy khác).
	 */
	private void requireAccess(CurrentEmployee current, PaymentAttempt attempt, WebDevice device) {
		String storeId = attempt.getStore().getStoreId();
		if (accessService.canAt(current, Permission.PAYMENT_RECONCILE, storeId)) {
			return;
		}
		var access = accessService.of(current);
		if (!storeId.equals(access.homeStoreId()) || !access.canAt(Permission.SALE_CREATE, storeId)) {
			throw new ApiException(ApiErrorCode.PAYMENT_ATTEMPT_NOT_FOUND);
		}
		if (device.web()) {
			device.require().requireRegister(attempt.getRegister().getRegisterId());
		}
	}

	private static ApiException notPending(PaymentAttempt attempt) {
		return new ApiException(ApiErrorCode.PAYMENT_NOT_PENDING,
				"Giao dịch " + attempt.getAttemptId() + " đang ở trạng thái " + attempt.getStatus().displayName(),
				Map.of("status", attempt.getStatus().name()));
	}

	PaymentAttemptDto toDto(PaymentAttempt attempt) {
		LocalDateTime now = LocalDateTime.now(clock);
		long left = attempt.isPending() ? Math.max(0, Duration.between(now, attempt.getExpiresAt()).toSeconds()) : 0;
		BillDto bill = attempt.getOrderId() == null ? null : billService.get(attempt.getOrderId());
		boolean pending = attempt.isPending();
		return new PaymentAttemptDto(attempt.getAttemptId(), attempt.getProvider(), attempt.getStatus(),
				attempt.getAmount(), attempt.getDescription(), pending ? attempt.getQrCode() : null,
				pending ? attempt.getCheckoutUrl() : null, pending ? attempt.getDeeplink() : null,
				attempt.getCreatedAt(), attempt.getExpiresAt(), left, attempt.getPaidAt(), attempt.getOrderId(), bill,
				attempt.hasOpenIssue() ? attempt.getIssue() : null, attempt.hasOpenIssue() ? attempt.getIssueDetail() : null,
				attempt.isSandbox());
	}

	private static String blankToNull(String value) {
		return value == null || value.isBlank() ? null : Texts.normalizeId(value);
	}
}
