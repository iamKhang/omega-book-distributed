package com.omegabook.common.enums;

/** Hình thức thanh toán cho nhà cung cấp. */
public enum SupplierPaymentMethod {
	BANK_TRANSFER(0, "Chuyển khoản"),
	CASH(1, "Tiền mặt");

	private final int code;
	private final String displayName;

	SupplierPaymentMethod(int code, String displayName) {
		this.code = code;
		this.displayName = displayName;
	}

	/** Giá trị lưu trong CSDL. */
	public int code() {
		return code;
	}

	public String displayName() {
		return displayName;
	}

	public static SupplierPaymentMethod fromCode(int code) {
		for (SupplierPaymentMethod value : values()) {
			if (value.code == code) {
				return value;
			}
		}
		throw new IllegalArgumentException("Mã không hợp lệ cho SupplierPaymentMethod: " + code);
	}
}
