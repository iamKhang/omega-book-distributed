package com.omegabook.server.payments.gateway;

/**
 * Lời gọi cổng lỗi.
 *
 * @see #uncertain()
 */
public class GatewayException extends RuntimeException {

	private static final long serialVersionUID = 1L;

	private final boolean uncertain;
	private final String resultCode;

	/**
	 * @param uncertain {@code true}: không biết cổng đã làm hay chưa (mất kết nối, hết thời gian chờ, lỗi 5xx); phải
	 *                  hỏi lại trạng thái. {@code false}: cổng trả lời rõ là từ chối.
	 */
	public GatewayException(String message, boolean uncertain, String resultCode) {
		super(message);
		this.uncertain = uncertain;
		this.resultCode = resultCode;
	}

	public boolean uncertain() {
		return uncertain;
	}

	public String resultCode() {
		return resultCode;
	}
}
