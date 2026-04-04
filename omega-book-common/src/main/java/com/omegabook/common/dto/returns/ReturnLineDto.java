package com.omegabook.common.dto.returns;

/**
 * Một sản phẩm khách trả.
 *
 * @param amount giá trị được tính lại cho khách (đã trừ giảm giá sản phẩm và phần khuyến mãi hóa đơn
 *               phân bổ cho dòng này)
 */
public record ReturnLineDto(String productId, String productName, int quantity, int restockQuantity,
		double amount) {
}
