package com.omegabook.common.enums;

/** Loại tồn của một sản phẩm tại một cửa hàng. */
public enum StockBucket {
	SELLABLE(0, "Hàng bán được"),
	DAMAGED(1, "Hàng lỗi");

	private final int code;
	private final String displayName;

	StockBucket(int code, String displayName) {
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

	public static StockBucket fromCode(int code) {
		for (StockBucket value : values()) {
			if (value.code == code) {
				return value;
			}
		}
		throw new IllegalArgumentException("Mã không hợp lệ cho StockBucket: " + code);
	}
}
