package com.omegabook.common.enums;

/**
 * Giao dịch cổng cần đối soát (màn hình Đối soát thanh toán). Tiền không bao giờ bị "mất": mọi trường hợp tiền tới mà
 * không thành hoá đơn bình thường đều được ghi một trong các vấn đề này cho tới khi có người xử lí.
 */
public enum PaymentIssue {
	/** Khách trả sau khi mã đã huỷ, hết hạn (hoặc đã thay bằng mã khác). */
	LATE_PAYMENT("Tiền tới sau khi mã đã huỷ hoặc hết hạn"),
	/** Số tiền cổng báo khác số tiền của mã. */
	AMOUNT_MISMATCH("Sai số tiền"),
	/** Đã nhận tiền nhưng không tạo được hoá đơn (hết hàng, giá đổi, voucher đã dùng, ca đã kết...). */
	ORDER_NOT_CREATED("Đã nhận tiền nhưng chưa tạo được hoá đơn"),
	/** Đơn (đơn tạm) đã hoàn tất hoặc bị xoá theo cách khác trước khi tiền tới. */
	ALREADY_COMPLETED("Đơn đã hoàn tất theo cách khác"),
	/** Thu ngân xác nhận tay đã nhận tiền, cổng chưa xác nhận. */
	MANUAL_CONFIRMED("Xác nhận tay, cổng chưa xác nhận"),
	/** Hoàn tiền qua cổng bị lỗi. */
	REFUND_FAILED("Hoàn tiền qua cổng lỗi");

	private final String displayName;

	PaymentIssue(String displayName) {
		this.displayName = displayName;
	}

	public String displayName() {
		return displayName;
	}
}
