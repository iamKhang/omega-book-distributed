package com.omegabook.server.payments.gateway;

/** Lời gọi về của cổng sai chữ kí hoặc sai định dạng: bỏ qua, chỉ ghi nhật ký. */
public class InvalidNotificationException extends RuntimeException {

	private static final long serialVersionUID = 1L;

	private final String outcome;

	public InvalidNotificationException(String outcome, String message) {
		super(message);
		this.outcome = outcome;
	}

	/** {@code INVALID_SIGNATURE} hoặc {@code MALFORMED}. */
	public String outcome() {
		return outcome;
	}
}
