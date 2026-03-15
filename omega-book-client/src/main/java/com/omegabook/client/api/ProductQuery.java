package com.omegabook.client.api;

import com.omegabook.common.enums.BookCategory;
import com.omegabook.common.enums.ProductKind;
import com.omegabook.common.enums.StationeryType;

/**
 * Bộ lọc tìm sản phẩm; trường {@code null} hoặc rỗng là không lọc.
 *
 * @param id         mã sản phẩm bắt đầu bằng chuỗi này
 * @param name       tên sản phẩm chứa chuỗi này
 * @param outOfStock {@code true} chỉ lấy sản phẩm hết hàng
 */
public record ProductQuery(String id, String name, ProductKind kind, BookCategory bookCategory,
		StationeryType stationeryType, Boolean outOfStock) {

	public static final ProductQuery ALL = new ProductQuery(null, null, null, null, null, null);

	String appendTo(String path, int page, int size) {
		return new QueryString().add("id", id).add("name", name).add("kind", kind).add("bookCategory", bookCategory)
				.add("stationeryType", stationeryType).add("outOfStock", Boolean.TRUE.equals(outOfStock) ? true : null)
				.add("page", page).add("size", size).appendTo(path);
	}
}
