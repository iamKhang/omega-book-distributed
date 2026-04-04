package com.omegabook.common.dto.returns;

/** Một sản phẩm khách nhận thay thế, tính theo giá bán hiện tại (gồm giảm giá sản phẩm). */
public record ExchangeLineDto(String productId, String productName, int quantity, double unitPrice,
		double unitDiscount, double lineTotal) {
}
