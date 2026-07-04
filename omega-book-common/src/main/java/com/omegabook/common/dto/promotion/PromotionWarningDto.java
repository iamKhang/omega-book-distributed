package com.omegabook.common.dto.promotion;

/**
 * Cảnh báo về chương trình (không chặn kích hoạt).
 *
 * @param type {@code OVERLAP}: sản phẩm có chương trình khác trùng thời gian; {@code BELOW_COST}: giá sau giảm thấp
 *             hơn giá vốn
 */
public record PromotionWarningDto(String type, String productId, String productName, String message) {
}
