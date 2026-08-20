package com.omegabook.fx.screens.catalog.products;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

import com.omegabook.client.api.ProductQuery;
import com.omegabook.common.enums.BookCategory;
import com.omegabook.common.enums.ProductKind;
import com.omegabook.common.enums.StationeryType;
import com.omegabook.fx.view.Choice;

/**
 * Đổi ô tìm và bộ lọc của màn hình Sản phẩm thành {@link ProductQuery}. Một ô tìm cho cả hai cách tìm của bản Swing:
 * chữ trông như mã (bắt đầu bằng {@code SP}, hoặc toàn chữ số/gạch với ít nhất 8 chữ số như ISBN, mã vạch) tìm theo mã
 * (mã sản phẩm bắt đầu bằng, đúng ISBN hoặc mã vạch); còn lại tìm theo tên (chứa, không phân biệt dấu).
 */
public final class ProductSearch {

	private static final Pattern PRODUCT_ID = Pattern.compile("(?i)SP\\d*");
	private static final Pattern CODE = Pattern.compile("(?i)(ISBN(1[03])?:?)?[0-9\\s-]*[0-9X]");

	private ProductSearch() {
	}

	/** Chữ tìm là mã sản phẩm, ISBN hoặc mã vạch (tìm theo mã thay vì theo tên). */
	public static boolean isCode(String text) {
		if (text == null || text.isBlank()) {
			return false;
		}
		String value = text.trim();
		if (PRODUCT_ID.matcher(value).matches()) {
			return true;
		}
		return CODE.matcher(value).matches() && value.chars().filter(Character::isDigit).count() >= 8;
	}

	/**
	 * @param category {@link BookCategory} hoặc {@link StationeryType} (bỏ qua nếu không khớp loại), {@code null}: tất
	 *                 cả
	 */
	public static ProductQuery query(String text, ProductKind kind, Enum<?> category, String brandId,
			boolean outOfStock) {
		String value = text == null || text.isBlank() ? null : text.trim();
		String id = isCode(value) ? value : null;
		String name = id == null ? value : null;
		BookCategory bookCategory = kind == ProductKind.BOOK && category instanceof BookCategory c ? c : null;
		StationeryType stationeryType = kind == ProductKind.STATIONERY && category instanceof StationeryType t ? t
				: null;
		return new ProductQuery(id, name, kind, bookCategory, stationeryType, outOfStock ? Boolean.TRUE : null, null,
				brandId);
	}

	/** Lựa chọn danh mục theo loại: thể loại sách, loại văn phòng phẩm; chưa chọn loại thì chỉ có "Tất cả". */
	public static List<Choice<Enum<?>>> categories(ProductKind kind, String allLabel) {
		List<Choice<Enum<?>>> result = new ArrayList<>();
		if (allLabel != null) {
			result.add(Choice.all(allLabel));
		}
		Enum<?>[] values = kind == ProductKind.BOOK ? BookCategory.values()
				: kind == ProductKind.STATIONERY ? StationeryType.values() : new Enum<?>[0];
		for (Enum<?> value : values) {
			result.add(new Choice<>(com.omegabook.client.format.Formats.label(value), value));
		}
		return result;
	}

	/** Tên danh mục (thể loại sách hoặc loại văn phòng phẩm) của sản phẩm. */
	public static String category(com.omegabook.common.dto.catalog.ProductDto product) {
		if (product.book() != null && product.book().category() != null) {
			return product.book().category().displayName();
		}
		if (product.stationery() != null && product.stationery().type() != null) {
			return product.stationery().type().displayName();
		}
		return "";
	}
}
