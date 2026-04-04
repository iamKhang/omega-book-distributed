package com.omegabook.common.enums;

/** Trạng thái duyệt của đơn đổi trả; {@link #code()} là giá trị cột {@code ReturnOrder.status}. */
public enum ReturnStatus {
	PENDING(0, "Đang chờ"),
	APPROVED(1, "Đã xác nhận"),
	REJECTED(2, "Đã từ chối");

	private final int code;
	private final String displayName;

	ReturnStatus(int code, String displayName) {
		this.code = code;
		this.displayName = displayName;
	}

	public int code() {
		return code;
	}

	public String displayName() {
		return displayName;
	}

	public static ReturnStatus fromCode(int code) {
		for (ReturnStatus status : values()) {
			if (status.code == code) {
				return status;
			}
		}
		throw new IllegalArgumentException("Trạng thái đơn đổi trả không hợp lệ: " + code);
	}
}
