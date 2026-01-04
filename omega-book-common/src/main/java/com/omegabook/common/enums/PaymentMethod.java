package com.omegabook.common.enums;

/** Phương thức thanh toán. CSDL cũ lưu Bill.payment: false = tiền mặt, true = ATM. */
public enum PaymentMethod {
	CASH("Tiền mặt"),
	ATM("ATM");

	private final String displayName;

	PaymentMethod(String displayName) {
		this.displayName = displayName;
	}

	public String displayName() {
		return displayName;
	}
}
