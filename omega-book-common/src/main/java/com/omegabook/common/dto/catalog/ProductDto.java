package com.omegabook.common.dto.catalog;

import com.omegabook.common.enums.ProductKind;

/**
 * Sản phẩm. Ảnh không nằm trong DTO này (tải riêng qua {@code /api/products/{id}/image}).
 *
 * @param price      giá bán (đã gồm VAT)
 * @param vat        thuế VAT (%)
 * @param inventory  số lượng tồn kho hiện tại
 * @param costPrice  giá nhập
 * @param hasImage   sản phẩm có ảnh hay không
 * @param book       thông tin sách, {@code null} nếu là văn phòng phẩm
 * @param stationery thông tin văn phòng phẩm, {@code null} nếu là sách
 */
public record ProductDto(String productId, String name, ProductKind kind, double price, double vat, int inventory,
		double costPrice, boolean hasImage, BookDetails book, StationeryDetails stationery) {
}
