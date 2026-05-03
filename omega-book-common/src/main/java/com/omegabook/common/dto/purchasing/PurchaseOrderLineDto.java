package com.omegabook.common.dto.purchasing;

import com.omegabook.common.enums.ProductKind;

/** Một dòng đơn đặt hàng. */
public record PurchaseOrderLineDto(String productId, String productName, ProductKind kind, double price,
		int quantity, Double discountPercent, double unitCost, double lineTotal, int receivedQuantity,
		int remainingQuantity) {
}
