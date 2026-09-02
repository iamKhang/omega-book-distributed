package com.omegabook.server.domain;

import java.time.LocalDateTime;

import com.omegabook.common.enums.PaymentAttemptStatus;
import com.omegabook.common.enums.PaymentIssue;
import com.omegabook.common.enums.PaymentProvider;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/**
 * Một lần tạo mã QR thanh toán qua cổng (V15). Vòng đời: {@code PENDING} → {@code PAID} (một lần duy nhất, dưới khoá
 * dòng) hoặc {@code CANCELLED}/{@code EXPIRED}/{@code FAILED}. Tiền tới khi không còn chờ (hay sai số tiền, không tạo
 * được hoá đơn) thì ghi {@link #getIssue() vấn đề} để đối soát, không bao giờ bỏ qua.
 */
@Entity
@Table(name = "PaymentAttempt")
public class PaymentAttempt {

	@Id
	@Column(name = "attemptID")
	private String attemptId;

	@Enumerated(EnumType.STRING)
	@Column(name = "provider", nullable = false)
	private PaymentProvider provider;

	@Column(name = "orderCode", nullable = false)
	private long orderCode;

	@Column(name = "providerOrderID", nullable = false)
	private String providerOrderId;

	/** PayOS: paymentLinkId; MoMo: requestId của lần tạo. */
	@Column(name = "providerRef")
	private String providerRef;

	/** Mã giao dịch của cổng khi đã nhận tiền (PayOS reference, MoMo transId). */
	@Column(name = "providerTransactionID")
	private String providerTransactionId;

	@Enumerated(EnumType.STRING)
	@Column(name = "status", nullable = false)
	private PaymentAttemptStatus status;

	@Column(name = "amount", nullable = false)
	private double amount;

	@Column(name = "paidAmount")
	private Double paidAmount;

	@Column(name = "description", nullable = false)
	private String description;

	@Column(name = "qrCode", columnDefinition = "text")
	private String qrCode;

	@Column(name = "checkoutUrl")
	private String checkoutUrl;

	@Column(name = "deeplink")
	private String deeplink;

	@Column(name = "sandbox", nullable = false)
	private boolean sandbox;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "storeID", nullable = false)
	private Store store;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "registerID", nullable = false)
	private Register register;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "cashSessionID", nullable = false)
	private CashSession cashSession;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "employeeID", nullable = false)
	private Employee employee;

	@Column(name = "draftID")
	private String draftId;

	/** Giỏ hàng lúc tạo mã ({@code CheckoutRequest} dạng JSON). */
	@Column(name = "checkoutRequest", nullable = false, columnDefinition = "text")
	private String checkoutRequest;

	@Column(name = "createdAt", nullable = false)
	private LocalDateTime createdAt;

	@Column(name = "expiresAt", nullable = false)
	private LocalDateTime expiresAt;

	@Column(name = "paidAt")
	private LocalDateTime paidAt;

	/** Lúc huỷ, hết hạn hay lỗi. */
	@Column(name = "closedAt")
	private LocalDateTime closedAt;

	/** Lần cuối server hỏi trạng thái ở cổng. */
	@Column(name = "lastCheckedAt")
	private LocalDateTime lastCheckedAt;

	@Column(name = "orderID")
	private String orderId;

	@Column(name = "payer")
	private String payer;

	@Column(name = "failureMessage")
	private String failureMessage;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "manualConfirmedBy")
	private Employee manualConfirmedBy;

	@Column(name = "manualConfirmedAt")
	private LocalDateTime manualConfirmedAt;

	@Column(name = "manualNote")
	private String manualNote;

	@Enumerated(EnumType.STRING)
	@Column(name = "issue")
	private PaymentIssue issue;

	@Column(name = "issueDetail")
	private String issueDetail;

	@Column(name = "issueAt")
	private LocalDateTime issueAt;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "resolvedBy")
	private Employee resolvedBy;

	@Column(name = "resolvedAt")
	private LocalDateTime resolvedAt;

	@Column(name = "resolutionNote")
	private String resolutionNote;

	protected PaymentAttempt() {
	}

	public static PaymentAttempt pending(String attemptId, PaymentProvider provider, long orderCode,
			String providerOrderId, double amount, String description, boolean sandbox, CashSession session,
			Employee employee, String draftId, String checkoutRequest, LocalDateTime createdAt,
			LocalDateTime expiresAt) {
		PaymentAttempt attempt = new PaymentAttempt();
		attempt.attemptId = attemptId;
		attempt.provider = provider;
		attempt.orderCode = orderCode;
		attempt.providerOrderId = providerOrderId;
		attempt.status = PaymentAttemptStatus.PENDING;
		attempt.amount = amount;
		attempt.description = description;
		attempt.sandbox = sandbox;
		attempt.cashSession = session;
		attempt.store = session.getStore();
		attempt.register = session.getRegister();
		attempt.employee = employee;
		attempt.draftId = draftId;
		attempt.checkoutRequest = checkoutRequest;
		attempt.createdAt = createdAt;
		attempt.expiresAt = expiresAt;
		return attempt;
	}

	/** Cổng đã tạo mã. */
	public void linkCreated(String providerRef, String qrCode, String checkoutUrl, String deeplink) {
		this.providerRef = providerRef;
		this.qrCode = qrCode;
		this.checkoutUrl = checkoutUrl;
		this.deeplink = deeplink;
	}

	public boolean isPending() {
		return status == PaymentAttemptStatus.PENDING;
	}

	public void close(PaymentAttemptStatus closedStatus, LocalDateTime at, String message) {
		if (!closedStatus.closedWithoutPayment()) {
			throw new IllegalArgumentException(closedStatus.name());
		}
		this.status = closedStatus;
		this.closedAt = at;
		if (message != null) {
			this.failureMessage = truncate(message, 500);
		}
	}

	/** Ghi nhận tiền đã tới (chỉ gọi dưới khoá dòng). Trạng thái thành {@code PAID} dù có tạo được hoá đơn hay không. */
	public void markPaid(double paidAmount, String transactionId, String payer, LocalDateTime at) {
		this.status = PaymentAttemptStatus.PAID;
		this.paidAmount = paidAmount;
		if (transactionId != null) {
			this.providerTransactionId = truncate(transactionId, 100);
		}
		if (payer != null) {
			this.payer = truncate(payer, 300);
		}
		this.paidAt = at;
	}

	/** Cổng xác nhận sau khi đã xác nhận tay: ghi số tiền, mã giao dịch của cổng. */
	public void confirmByGateway(double paidAmount, String transactionId, String payer) {
		this.paidAmount = paidAmount;
		if (transactionId != null) {
			this.providerTransactionId = truncate(transactionId, 100);
		}
		if (payer != null && this.payer == null) {
			this.payer = truncate(payer, 300);
		}
	}

	public void attachBill(String orderId) {
		this.orderId = orderId;
	}

	public void manualConfirm(Employee by, LocalDateTime at, String note) {
		this.manualConfirmedBy = by;
		this.manualConfirmedAt = at;
		this.manualNote = truncate(note, 700);
	}

	public void flag(PaymentIssue issue, String detail, LocalDateTime at) {
		this.issue = issue;
		this.issueDetail = truncate(detail, 1000);
		this.issueAt = at;
		this.resolvedAt = null;
		this.resolvedBy = null;
		this.resolutionNote = null;
	}

	public void resolve(Employee by, LocalDateTime at, String note) {
		this.resolvedBy = by;
		this.resolvedAt = at;
		this.resolutionNote = truncate(note, 500);
	}

	public void checked(LocalDateTime at) {
		this.lastCheckedAt = at;
	}

	private static String truncate(String value, int max) {
		return value == null || value.length() <= max ? value : value.substring(0, max);
	}

	public String getAttemptId() {
		return attemptId;
	}

	public PaymentProvider getProvider() {
		return provider;
	}

	public long getOrderCode() {
		return orderCode;
	}

	public String getProviderOrderId() {
		return providerOrderId;
	}

	public String getProviderRef() {
		return providerRef;
	}

	public String getProviderTransactionId() {
		return providerTransactionId;
	}

	public PaymentAttemptStatus getStatus() {
		return status;
	}

	public double getAmount() {
		return amount;
	}

	public Double getPaidAmount() {
		return paidAmount;
	}

	public String getDescription() {
		return description;
	}

	public String getQrCode() {
		return qrCode;
	}

	public String getCheckoutUrl() {
		return checkoutUrl;
	}

	public String getDeeplink() {
		return deeplink;
	}

	public boolean isSandbox() {
		return sandbox;
	}

	public Store getStore() {
		return store;
	}

	public Register getRegister() {
		return register;
	}

	public CashSession getCashSession() {
		return cashSession;
	}

	public Employee getEmployee() {
		return employee;
	}

	public String getDraftId() {
		return draftId;
	}

	public String getCheckoutRequest() {
		return checkoutRequest;
	}

	public LocalDateTime getCreatedAt() {
		return createdAt;
	}

	public LocalDateTime getExpiresAt() {
		return expiresAt;
	}

	public LocalDateTime getPaidAt() {
		return paidAt;
	}

	public LocalDateTime getClosedAt() {
		return closedAt;
	}

	public LocalDateTime getLastCheckedAt() {
		return lastCheckedAt;
	}

	public String getOrderId() {
		return orderId;
	}

	public String getPayer() {
		return payer;
	}

	public String getFailureMessage() {
		return failureMessage;
	}

	public Employee getManualConfirmedBy() {
		return manualConfirmedBy;
	}

	public LocalDateTime getManualConfirmedAt() {
		return manualConfirmedAt;
	}

	public String getManualNote() {
		return manualNote;
	}

	public PaymentIssue getIssue() {
		return issue;
	}

	public String getIssueDetail() {
		return issueDetail;
	}

	public LocalDateTime getIssueAt() {
		return issueAt;
	}

	public Employee getResolvedBy() {
		return resolvedBy;
	}

	public LocalDateTime getResolvedAt() {
		return resolvedAt;
	}

	public String getResolutionNote() {
		return resolutionNote;
	}

	public boolean hasOpenIssue() {
		return issue != null && resolvedAt == null;
	}
}
