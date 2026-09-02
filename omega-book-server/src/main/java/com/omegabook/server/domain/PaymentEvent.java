package com.omegabook.server.domain;

import java.time.LocalDateTime;

import com.omegabook.common.enums.PaymentProvider;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Nhật ký một lần gọi cổng hoặc cổng gọi về (V15). Chỉ thêm. Nội dung đã bỏ chữ kí và khoá. */
@Entity
@Table(name = "PaymentEvent")
public class PaymentEvent {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	@Column(name = "eventID")
	private Long id;

	@Column(name = "attemptID")
	private String attemptId;

	@Column(name = "refundID")
	private Long refundId;

	@Enumerated(EnumType.STRING)
	@Column(name = "provider", nullable = false)
	private PaymentProvider provider;

	@Column(name = "kind", nullable = false)
	private String kind;

	@Column(name = "outcome", nullable = false)
	private String outcome;

	@Column(name = "httpStatus")
	private Integer httpStatus;

	@Column(name = "resultCode")
	private String resultCode;

	@Column(name = "message")
	private String message;

	@Column(name = "employeeID")
	private String employeeId;

	@Column(name = "remoteAddress")
	private String remoteAddress;

	@Column(name = "payload", columnDefinition = "text")
	private String payload;

	@Column(name = "at", nullable = false)
	private LocalDateTime at;

	protected PaymentEvent() {
	}

	public PaymentEvent(String attemptId, Long refundId, PaymentProvider provider, String kind, String outcome,
			Integer httpStatus, String resultCode, String message, String employeeId, String remoteAddress,
			String payload, LocalDateTime at) {
		this.attemptId = attemptId;
		this.refundId = refundId;
		this.provider = provider;
		this.kind = kind;
		this.outcome = outcome;
		this.httpStatus = httpStatus;
		this.resultCode = cut(resultCode, 40);
		this.message = cut(message, 1000);
		this.employeeId = employeeId;
		this.remoteAddress = cut(remoteAddress, 100);
		this.payload = cut(payload, 20_000);
		this.at = at;
	}

	private static String cut(String value, int max) {
		return value == null || value.length() <= max ? value : value.substring(0, max);
	}

	public Long getId() {
		return id;
	}

	public String getAttemptId() {
		return attemptId;
	}

	public Long getRefundId() {
		return refundId;
	}

	public PaymentProvider getProvider() {
		return provider;
	}

	public String getKind() {
		return kind;
	}

	public String getOutcome() {
		return outcome;
	}

	public Integer getHttpStatus() {
		return httpStatus;
	}

	public String getResultCode() {
		return resultCode;
	}

	public String getMessage() {
		return message;
	}

	public String getEmployeeId() {
		return employeeId;
	}

	public String getPayload() {
		return payload;
	}

	public LocalDateTime getAt() {
		return at;
	}
}
