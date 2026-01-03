package com.omegabook.common.dto.sales;

public record BillLineDto(String productId, String productName, int quantity, double unitPrice, double vat,
		double discountAmount, double lineTotal) {
}
