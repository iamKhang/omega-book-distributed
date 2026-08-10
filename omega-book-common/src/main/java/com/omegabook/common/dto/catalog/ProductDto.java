package com.omegabook.common.dto.catalog;

import java.util.List;

import com.omegabook.common.enums.ProductKind;

/**
 * Sản phẩm. Nội dung ảnh không nằm trong DTO này (tải riêng qua {@code /api/products/{id}/images/{imageId}}).
 *
 * @param vat        thuế VAT (%)
 * @param price          giá bán đã gồm VAT; với sách là giá bìa
 * @param inventory      tổng tồn bán được của cả chuỗi
 * @param storeInventory tồn bán được tại cửa hàng của người gọi
 * @param costPrice      giá vốn bình quân (tính từ các phiếu nhập)
 * @param hasImage   sản phẩm có ít nhất một ảnh
 * @param imageIds   mã các ảnh theo thứ tự hiển thị, ảnh chính đứng đầu (rỗng nếu không có ảnh)
 * @param book       thông tin sách, {@code null} nếu là văn phòng phẩm
 * @param stationery thông tin văn phòng phẩm, {@code null} nếu là sách
 * @param isbn       ISBN-13, {@code null} nếu chưa có
 * @param barcode    mã vạch EAN/GTIN, {@code null} nếu chưa có
 */
public record ProductDto(String productId, String name, ProductKind kind, double price, double vat, int inventory,
		int storeInventory, double costPrice, boolean hasImage, List<String> imageIds, BookDetails book,
		StationeryDetails stationery, String isbn, String barcode) {

	public ProductDto {
		// Không để null: phản hồi thiếu trường này (server phiên bản cũ) coi như sản phẩm không có ảnh
		imageIds = imageIds == null ? List.of() : List.copyOf(imageIds);
	}
}
