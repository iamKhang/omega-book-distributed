package com.omegabook.server.domain;

import java.time.LocalDateTime;

import com.omegabook.common.enums.VoucherRejectReason;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Một lần nhân viên nhập mã voucher sai (chống dò mã). Quản lí mở khoá thì các lần sai được đánh dấu đã xoá. */
@Entity
@Table(name = "VoucherFailedAttempt")
public class VoucherFailedAttempt {

	/** Độ dài tối đa của chuỗi đã nhập được lưu. */
	public static final int MAX_INPUT = 40;

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	@Column(name = "attemptID")
	private Long id;

	@Column(name = "employeeID", nullable = false)
	private String employeeId;

	@Column(name = "storeID")
	private String storeId;

	@Column(name = "input", nullable = false, length = MAX_INPUT)
	private String input;

	@Enumerated(EnumType.STRING)
	@Column(name = "reason", nullable = false, length = 30)
	private VoucherRejectReason reason;

	@Column(name = "at", nullable = false)
	private LocalDateTime attemptedAt;

	@Column(name = "cleared", nullable = false)
	private boolean cleared;

	@Column(name = "clearedAt")
	private LocalDateTime clearedAt;

	@Column(name = "clearedBy")
	private String clearedBy;

	protected VoucherFailedAttempt() {
	}

	public VoucherFailedAttempt(String employeeId, String storeId, String input, VoucherRejectReason reason,
			LocalDateTime attemptedAt) {
		this.employeeId = employeeId;
		this.storeId = storeId;
		String text = input == null ? "" : input.strip();
		this.input = text.length() <= MAX_INPUT ? text : text.substring(0, MAX_INPUT);
		this.reason = reason;
		this.attemptedAt = attemptedAt;
	}

	public Long getId() {
		return id;
	}

	public String getEmployeeId() {
		return employeeId;
	}

	public String getStoreId() {
		return storeId;
	}

	public String getInput() {
		return input;
	}

	public VoucherRejectReason getReason() {
		return reason;
	}

	public LocalDateTime getAttemptedAt() {
		return attemptedAt;
	}

	public boolean isCleared() {
		return cleared;
	}

	public LocalDateTime getClearedAt() {
		return clearedAt;
	}

	public String getClearedBy() {
		return clearedBy;
	}
}
