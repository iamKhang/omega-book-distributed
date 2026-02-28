package com.omegabook.server.catalog;

import com.omegabook.common.enums.BookCategory;
import com.omegabook.common.enums.ProductKind;
import com.omegabook.common.enums.StationeryType;

/**
 * Bộ lọc danh sách sản phẩm. Trường {@code null}/rỗng nghĩa là không lọc theo trường đó.
 *
 * @param id         mã sản phẩm bắt đầu bằng chuỗi này
 * @param name       tên sản phẩm chứa chuỗi này (không phân biệt hoa thường)
 * @param outOfStock chỉ lấy sản phẩm đã hết hàng
 */
record ProductFilter(String id, String name, ProductKind kind, BookCategory bookCategory,
		StationeryType stationeryType, boolean outOfStock) {
}
