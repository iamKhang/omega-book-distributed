package com.omegabook.common.enums;

/**
 * Trạng thái hoàn tiền của đơn đổi trả; {@link #code()} là giá trị cột {@code ReturnOrder.refundStatus}.
 * <p>
 * Tiền hoàn không lấy từ két: khách để lại số tài khoản, kế toán chuyển khoản trong hạn
 * rồi đánh dấu {@link #REFUNDED}.
 */
public enum RefundStatus {
	/** Không có tiền phải hoàn, hoặc đơn chưa được duyệt. */
	NONE(0, "Không"),
	/** Đơn đã duyệt, đang chờ kế toán chuyển khoản. */
	PENDING(1, "Chờ hoàn tiền"),
	REFUNDED(2, "Đã hoàn tiền");

	private final int code;
	private final String displayName;

	RefundStatus(int code, String displayName) {
		this.code = code;
		this.displayName = displayName;
	}

	public int code() {
		return code;
	}

	public String displayName() {
		return displayName;
	}

	public static RefundStatus fromCode(int code) {
		for (RefundStatus status : values()) {
			if (status.code == code) {
				return status;
			}
		}
		throw new IllegalArgumentException("Trạng thái hoàn tiền không hợp lệ: " + code);
	}
}
