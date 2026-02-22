package com.omegabook.server.domain;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * Ca làm việc = một phiên đăng nhập. Ca đang mở ({@code endedAt = null}) nghĩa là
 * tài khoản đang đăng nhập; token chỉ hợp lệ khi ca của nó còn mở.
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

	protected Shift() {
	}

	public static Shift open(String shiftId, String accountId, LocalDateTime now) {
		Shift shift = new Shift();
		shift.shiftId = shiftId;
		shift.accountId = accountId;
		shift.startedAt = now;
		return shift;
	}

	public void close(LocalDateTime now) {
		if (endedAt == null) {
			endedAt = now;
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
}
