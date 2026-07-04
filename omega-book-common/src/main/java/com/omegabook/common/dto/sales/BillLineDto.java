package com.omegabook.common.dto.sales;

/**
 * Một dòng hoá đơn.
 *
 * @param promotionName khuyến mãi sản phẩm dòng này được hưởng, {@code null} nếu không có
 * @param returnable    {@code false}: hàng khuyến mãi không đổi trả (chỉ đổi được hàng lỗi cùng sản phẩm)
 */
public record BillLineDto(String productId, String productName, int quantity, double unitPrice, double vat,
		double discountAmount, double lineTotal, String promotionName, boolean returnable) {
}
