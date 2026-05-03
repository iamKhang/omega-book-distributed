package com.omegabook.common.enums;

/** Loại phát sinh trên sổ công nợ nhà cung cấp. */
public enum SupplierTransactionType {
	PURCHASE(0, "Nhập hàng"),
	RETURN(1, "Trả hàng"),
	PAYMENT(2, "Thanh toán");

	private final int code;
	private final String displayName;

	SupplierTransactionType(int code, String displayName) {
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

	public static SupplierTransactionType fromCode(int code) {
		for (SupplierTransactionType value : values()) {
			if (value.code == code) {
				return value;
			}
		}
		throw new IllegalArgumentException("Mã không hợp lệ cho SupplierTransactionType: " + code);
	}
}
