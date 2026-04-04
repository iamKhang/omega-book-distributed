package com.omegabook.common.enums;

/**
 * Loại đơn đổi trả. CSDL cũ lưu ở cột bit {@code ReturnOrder.type}: 1 = trả hàng (hoàn tiền),
 * 0 = đổi hàng.
 */
public enum ReturnType {
	/** Khách trả hàng và được hoàn tiền (chuyển khoản). */
	REFUND("Trả hàng"),
	/** Khách đổi sang sản phẩm khác (hoặc cùng sản phẩm), bù chênh lệch nếu có. */
	EXCHANGE("Đổi hàng");

	private final String displayName;

	ReturnType(String displayName) {
		this.displayName = displayName;
	}

	public String displayName() {
		return displayName;
	}

	public boolean legacyBit() {
		return this == REFUND;
	}

	public static ReturnType fromLegacyBit(boolean value) {
		return value ? REFUND : EXCHANGE;
	}
}
