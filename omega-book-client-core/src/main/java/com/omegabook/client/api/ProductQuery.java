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
 * @param publisher  nhà xuất bản chứa chuỗi này (sách)
 * @param brandId    mã thương hiệu (văn phòng phẩm)
 */
public record ProductQuery(String id, String name, ProductKind kind, BookCategory bookCategory,
		StationeryType stationeryType, Boolean outOfStock, String publisher, String brandId) {

	public static final ProductQuery ALL = new ProductQuery(null, null, null, null, null, null);

	public ProductQuery(String id, String name, ProductKind kind, BookCategory bookCategory,
			StationeryType stationeryType, Boolean outOfStock) {
		this(id, name, kind, bookCategory, stationeryType, outOfStock, null, null);
	}

	String appendTo(String path, int page, int size) {
		return new QueryString().add("id", id).add("name", name).add("kind", kind).add("bookCategory", bookCategory)
				.add("stationeryType", stationeryType).add("outOfStock", Boolean.TRUE.equals(outOfStock) ? true : null)
				.add("publisher", publisher).add("brandId", brandId).add("page", page).add("size", size).appendTo(path);
	}
}
