package com.omegabook.common.enums;

/** Hoàn tiền qua cổng thanh toán (MoMo), hoặc việc chuyển khoản hoàn tay khi cổng không có API hoàn tiền (PayOS). */
public enum GatewayRefundStatus {
	/** Đang gửi, hoặc đã gửi mà chưa biết kết quả (mất kết nối): server hỏi lại cổng. */
	PENDING("Đang hoàn"),
	SUCCEEDED("Đã hoàn qua cổng"),
	/** Cổng từ chối; kế toán thử lại hoặc hoàn bằng chuyển khoản. */
	FAILED("Hoàn qua cổng lỗi"),
	/** Cổng không hỗ trợ hoàn tiền: nhân viên chuyển khoản tay rồi ghi nhận. */
	MANUAL("Chờ chuyển khoản tay"),
	/** Đã hoàn bằng cách khác (chuyển khoản) và ghi nhận. */
	DONE_MANUALLY("Đã hoàn tay");

	private final String displayName;

	GatewayRefundStatus(String displayName) {
		this.displayName = displayName;
	}

	public String displayName() {
		return displayName;
	}
}
