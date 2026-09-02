package com.omegabook.common.enums;

/**
 * Cổng thanh toán điện tử. Thêm cổng mới (VNPay, ZaloPay...): thêm hằng ở đây và ở {@link PaymentMethod}, cài đặt
 * {@code PaymentGateway} ở server; luồng bán hàng không đổi.
 */
public enum PaymentProvider {
	PAYOS("PayOS"),
	MOMO("MoMo");

	private final String displayName;

	PaymentProvider(String displayName) {
		this.displayName = displayName;
	}

	public String displayName() {
		return displayName;
	}

	public PaymentMethod method() {
		return switch (this) {
		case PAYOS -> PaymentMethod.PAYOS;
		case MOMO -> PaymentMethod.MOMO;
		};
	}
}
