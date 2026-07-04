package com.omegabook.common.enums;

/** Loại chương trình khuyến mãi. */
public enum PromotionKind {
	/** Giảm trên từng sản phẩm trong danh sách. */
	PRODUCT("Khuyến mãi sản phẩm"),
	/** Giảm trên tổng hoá đơn. */
	ORDER("Khuyến mãi hoá đơn");

	private final String displayName;

	PromotionKind(String displayName) {
		this.displayName = displayName;
	}

	public String displayName() {
		return displayName;
	}
}
