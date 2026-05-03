package com.omegabook.common.enums;

/** Trạng thái phiếu kiểm kê. */
public enum StocktakeStatus {
	OPEN(0, "Đang kiểm"),
	BALANCED(1, "Đã cân bằng"),
	CANCELLED(2, "Đã huỷ");

	private final int code;
	private final String displayName;

	StocktakeStatus(int code, String displayName) {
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

	public static StocktakeStatus fromCode(int code) {
		for (StocktakeStatus value : values()) {
			if (value.code == code) {
				return value;
			}
		}
		throw new IllegalArgumentException("Mã không hợp lệ cho StocktakeStatus: " + code);
	}
}
