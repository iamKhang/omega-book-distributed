package com.omegabook.common.enums;

/**
 * Cách giảm giá của một chương trình khuyến mãi.
 * <p>
 * Server lưu tên hằng số ở cột {@code Promotion.discountMethod}. Cột cũ {@code Promotion.typeDiscount} (ORDINAL,
 * 0 = phần trăm, 1 = số tiền) vẫn được ghi cho các màn hình RMI còn đọc bảng này; đồng giá ghi là 1.
 */
public enum DiscountType {
	/** Giảm theo phần trăm giá bán (khuyến mãi sản phẩm) hoặc tổng tiền (khuyến mãi hoá đơn). */
	PERCENT("Giảm %"),
	/** Giảm một số tiền cố định trên một sản phẩm hoặc trên hoá đơn. */
	PRICE("Giảm tiền"),
	/** Đồng giá: bán với một giá cố định. Chỉ dùng cho khuyến mãi sản phẩm. */
	FIXED_PRICE("Đồng giá");

	private final String displayName;

	DiscountType(String displayName) {
		this.displayName = displayName;
	}

	public String displayName() {
		return displayName;
	}
}
