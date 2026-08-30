package com.omegabook.common.dto.admin;

/** Giới hạn ảnh sản phẩm đang áp dụng (Cài đặt hệ thống). */
public record CatalogLimitsDto(int maxImagesPerProduct, long maxImageBytes) {

	public static final CatalogLimitsDto DEFAULT = new CatalogLimitsDto(10, 5L * 1024 * 1024);
}
