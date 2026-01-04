package com.omegabook.common.enums;

/**
 * Kiểu giảm giá của khuyến mãi. Thứ tự khai báo khớp với ORDINAL trong CSDL cũ
 * (Promotion.typeDiscount): 0 = phần trăm, 1 = số tiền cố định.
 */
public enum DiscountType {
	PERCENT,
	PRICE
}
