package com.omegabook.server.domain;

import java.time.LocalDateTime;

import com.omegabook.common.enums.SessionEndReason;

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
 * Phiên đăng nhập (bảng {@code Shift} của hệ thống cũ). Phiên đang mở ({@code endedAt = null}) nghĩa là tài khoản
 * đang đăng nhập; token chỉ hợp lệ khi phiên của nó còn mở. Khác với ca thu ngân ({@link CashSession}).
 */
@Entity
@Table(name = "Shift")
public class Shift {

	@Id
	@Column(name = "shiftID")
	private String shiftId;

	@Column(name = "startedAt")
	private LocalDateTime startedAt;

	@Column(name = "endedAt")
	private LocalDateTime endedAt;

	@Column(name = "accountID")
	private String accountId;

	/** Cửa hàng gốc lúc đăng nhập. */
	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "storeID")
	private Store store;

	@Column(name = "clientAddress", length = 64)
	private String clientAddress;

	@Enumerated(EnumType.STRING)
	@Column(name = "endReason", length = 20)
	private SessionEndReason endReason;

	/** Người đăng xuất từ xa. */
	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "endedBy")
	private Employee endedBy;

	protected Shift() {
	}

	public static Shift open(String shiftId, String accountId, Store store, String clientAddress, LocalDateTime now) {
		Shift shift = new Shift();
		shift.shiftId = shiftId;
		shift.accountId = accountId;
		shift.store = store;
		shift.clientAddress = clientAddress;
		shift.startedAt = now;
		return shift;
	}

	public void close(LocalDateTime now, SessionEndReason reason) {
		close(now, reason, null);
	}

	public void close(LocalDateTime now, SessionEndReason reason, Employee endedBy) {
		if (endedAt == null) {
			endedAt = now;
			endReason = reason;
			this.endedBy = endedBy;
		}
	}

	public boolean isOpen() {
		return endedAt == null;
	}

	public String getShiftId() {
		return shiftId;
	}

	public LocalDateTime getStartedAt() {
		return startedAt;
	}

	public LocalDateTime getEndedAt() {
		return endedAt;
	}

	public String getAccountId() {
		return accountId;
	}

	public Store getStore() {
		return store;
	}

	public String getClientAddress() {
		return clientAddress;
	}

	public SessionEndReason getEndReason() {
		return endReason;
	}

	public Employee getEndedBy() {
		return endedBy;
	}
}
