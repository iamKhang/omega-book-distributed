package com.omegabook.server.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.Embedded;

/** Số tờ một mệnh giá khi mở ca ({@code OPENING}) hoặc kết ca ({@code CLOSING}). */
@Embeddable
public class SessionCount {

	public static final String OPENING = "OPENING";
	public static final String CLOSING = "CLOSING";

	@Column(name = "phase", nullable = false, length = 10)
	private String phase;

	@Embedded
	private CashCount count;

	protected SessionCount() {
	}

	SessionCount(String phase, CashCount count) {
		this.phase = phase;
		this.count = count;
	}

	public String getPhase() {
		return phase;
	}

	public CashCount getCount() {
		return count;
	}
}
