package com.omegabook.common.dto.purchasing;

import com.omegabook.common.enums.ProductKind;

/**
 * Sản phẩm sắp hết tại một cửa hàng, kèm số lượng nên đặt = tối thiểu x 2 - (tồn + đang đặt).
 */
public record ReorderSuggestionDto(String productId, String productName, ProductKind kind, double price,
		double costPrice, int onHand, int onOrder, int minQuantity, int suggestedQuantity) {
}
