package com.omegabook.server.domain;

import java.time.LocalDateTime;

import com.omegabook.common.enums.GatewayRefundStatus;
import com.omegabook.common.enums.PaymentProvider;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/** Hoàn tiền của một giao dịch cổng (V15): theo đơn đổi trả, hoặc hoàn cả giao dịch không thành hoá đơn. */
@Entity
@Table(name = "GatewayRefund")
public class GatewayRefund {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	@Column(name = "refundID")
	private Long id;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "attemptID", nullable = false)
	private PaymentAttempt attempt;

	@Column(name = "returnOrderID")
	private String returnOrderId;

	@Enumerated(EnumType.STRING)
	@Column(name = "provider", nullable = false)
	private PaymentProvider provider;

	@Column(name = "amount", nullable = false)
	private double amount;

	@Enumerated(EnumType.STRING)
	@Column(name = "status", nullable = false)
	private GatewayRefundStatus status;

	@Column(name = "providerRefundID", nullable = false)
	private String providerRefundId;

	@Column(name = "providerTransactionID")
	private String providerTransactionId;

	@Column(name = "message")
	private String message;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "createdBy")
	private Employee createdBy;

	@Column(name = "createdAt", nullable = false)
	private LocalDateTime createdAt;

	@Column(name = "completedAt")
	private LocalDateTime completedAt;

	@Column(name = "lastCheckedAt")
	private LocalDateTime lastCheckedAt;

	protected GatewayRefund() {
	}

	public GatewayRefund(PaymentAttempt attempt, String returnOrderId, double amount, GatewayRefundStatus status,
			String providerRefundId, Employee createdBy, LocalDateTime createdAt) {
		this.attempt = attempt;
		this.returnOrderId = returnOrderId;
		this.provider = attempt.getProvider();
		this.amount = amount;
		this.status = status;
		this.providerRefundId = providerRefundId;
		this.createdBy = createdBy;
		this.createdAt = createdAt;
	}

	public void succeeded(String transactionId, String message, LocalDateTime at) {
		this.status = GatewayRefundStatus.SUCCEEDED;
		this.providerTransactionId = transactionId;
		this.message = cut(message);
		this.completedAt = at;
	}

	public void failed(String message, LocalDateTime at) {
		this.status = GatewayRefundStatus.FAILED;
		this.message = cut(message);
		this.lastCheckedAt = at;
	}

	/** Gửi lại: cần mã đơn hoàn mới (cổng từ chối mã đã dùng). */
	public void retry(String providerRefundId, LocalDateTime at) {
		this.status = GatewayRefundStatus.PENDING;
		this.providerRefundId = providerRefundId;
		this.message = null;
		this.lastCheckedAt = at;
	}

	public void unknown(String message, LocalDateTime at) {
		this.status = GatewayRefundStatus.PENDING;
		this.message = cut(message);
		this.lastCheckedAt = at;
	}

	public void doneManually(String message, LocalDateTime at) {
		this.status = GatewayRefundStatus.DONE_MANUALLY;
		this.message = cut(message);
		this.completedAt = at;
	}

	private static String cut(String value) {
		return value == null || value.length() <= 500 ? value : value.substring(0, 500);
	}

	public Long getId() {
		return id;
	}

	public PaymentAttempt getAttempt() {
		return attempt;
	}

	public String getReturnOrderId() {
		return returnOrderId;
	}

	public PaymentProvider getProvider() {
		return provider;
	}

	public double getAmount() {
		return amount;
	}

	public GatewayRefundStatus getStatus() {
		return status;
	}

	public String getProviderRefundId() {
		return providerRefundId;
	}

	public String getProviderTransactionId() {
		return providerTransactionId;
	}

	public String getMessage() {
		return message;
	}

	public Employee getCreatedBy() {
		return createdBy;
	}

	public LocalDateTime getCreatedAt() {
		return createdAt;
	}

	public LocalDateTime getCompletedAt() {
		return completedAt;
	}

	public LocalDateTime getLastCheckedAt() {
		return lastCheckedAt;
	}
}
