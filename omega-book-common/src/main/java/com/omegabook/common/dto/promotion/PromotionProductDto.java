package com.omegabook.common.dto.promotion;

/**
 * Sản phẩm trong khuyến mãi sản phẩm.
 *
 * @param price          giá bán hiện tại
 * @param promotionPrice giá sau khi giảm theo chương trình này
 * @param costPrice      giá vốn hiện tại, {@code null} nếu chưa có
 */
public record PromotionProductDto(String productId, String name, double price, double promotionPrice,
		Double costPrice) {
}
