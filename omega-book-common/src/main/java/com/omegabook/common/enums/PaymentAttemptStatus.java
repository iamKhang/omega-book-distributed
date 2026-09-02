package com.omegabook.common.enums;

/** Trạng thái một lần tạo mã thanh toán qua cổng. */
public enum PaymentAttemptStatus {
	/** Đã tạo mã, chờ khách thanh toán. */
	PENDING("Chờ thanh toán"),
	/** Cổng (hoặc người có quyền xác nhận tay) báo đã nhận tiền. */
	PAID("Đã thanh toán"),
	/** Thu ngân huỷ (hoặc tạo mã mới thay). */
	CANCELLED("Đã huỷ"),
	EXPIRED("Hết hạn"),
	/** Không tạo được mã (cổng từ chối, không kết nối được). */
	FAILED("Lỗi");

	private final String displayName;

	PaymentAttemptStatus(String displayName) {
		this.displayName = displayName;
	}

	public String displayName() {
		return displayName;
	}

	/** Kết thúc mà không có tiền: tiền tới sau đó phải đối soát. */
	public boolean closedWithoutPayment() {
		return this == CANCELLED || this == EXPIRED || this == FAILED;
	}
}
