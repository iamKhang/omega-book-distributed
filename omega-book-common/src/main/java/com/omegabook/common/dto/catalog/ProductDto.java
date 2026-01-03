package com.omegabook.common.dto.catalog;

import com.omegabook.common.enums.ProductKind;

/**
 * @param price     giá bán (đã gồm VAT)
 * @param vat       thuế VAT (%)
 * @param inventory số lượng tồn kho hiện tại
 */
public record ProductDto(String productId, String name, ProductKind kind, double price, double vat,
		int inventory) {
}
