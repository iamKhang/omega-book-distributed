package com.omegabook.common.enums;

/** Trạng thái phiếu chuyển kho giữa hai cửa hàng. */
public enum TransferStatus {
	IN_TRANSIT(0, "Đang chuyển"),
	RECEIVED(1, "Đã nhận"),
	CANCELLED(2, "Đã huỷ");

	private final int code;
	private final String displayName;

	TransferStatus(int code, String displayName) {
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

	public static TransferStatus fromCode(int code) {
		for (TransferStatus value : values()) {
			if (value.code == code) {
				return value;
			}
		}
		throw new IllegalArgumentException("Mã không hợp lệ cho TransferStatus: " + code);
	}
}
