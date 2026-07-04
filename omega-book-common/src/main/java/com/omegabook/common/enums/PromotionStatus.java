package com.omegabook.common.enums;

/**
 * Trạng thái chương trình khuyến mãi khi hiển thị. "Sắp diễn ra", "Đang diễn ra", "Đã kết thúc" suy ra từ ngày của
 * chương trình đã kích hoạt; "Đã dừng" có hiệu lực ngay lúc dừng.
 */
public enum PromotionStatus {
	DRAFT("Nháp"),
	SCHEDULED("Sắp diễn ra"),
	RUNNING("Đang diễn ra"),
	ENDED("Đã kết thúc"),
	STOPPED("Đã dừng");

	private final String displayName;

	PromotionStatus(String displayName) {
		this.displayName = displayName;
	}

	public String displayName() {
		return displayName;
	}

	/** Chương trình còn sửa được mọi thông tin (chưa bắt đầu áp dụng). */
	public boolean fullyEditable() {
		return this == DRAFT || this == SCHEDULED;
	}
}
