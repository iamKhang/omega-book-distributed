package com.omegabook.common.enums;

/** Thao tác trên chương trình khuyến mãi, ghi vào lịch sử của chương trình. */
public enum PromotionAction {
	CREATED("Tạo"),
	UPDATED("Sửa"),
	ACTIVATED("Kích hoạt"),
	STOPPED("Dừng");

	private final String displayName;

	PromotionAction(String displayName) {
		this.displayName = displayName;
	}

	public String displayName() {
		return displayName;
	}
}
