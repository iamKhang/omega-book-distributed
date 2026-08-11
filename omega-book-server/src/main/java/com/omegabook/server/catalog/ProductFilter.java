package com.omegabook.server.catalog;

import com.omegabook.common.enums.BookCategory;
import com.omegabook.common.enums.ProductKind;
import com.omegabook.common.enums.StationeryType;

/**
 * Bộ lọc danh sách sản phẩm. Trường {@code null}/rỗng nghĩa là không lọc theo trường đó.
 *
 * @param id         mã sản phẩm bắt đầu bằng chuỗi này, hoặc ISBN (10/13 số) / mã vạch đúng bằng chuỗi này
 * @param name       tên sản phẩm chứa chuỗi này (không phân biệt hoa thường)
 * @param outOfStock chỉ lấy sản phẩm đã hết hàng
 * @param publisher  nhà xuất bản chứa chuỗi này (sách)
 * @param brandId    mã thương hiệu (văn phòng phẩm)
 */
record ProductFilter(String id, String name, ProductKind kind, BookCategory bookCategory,
		StationeryType stationeryType, boolean outOfStock, String publisher, String brandId) {

	ProductFilter(String id, String name, ProductKind kind, BookCategory bookCategory, StationeryType stationeryType,
			boolean outOfStock) {
		this(id, name, kind, bookCategory, stationeryType, outOfStock, null, null);
	}
}
