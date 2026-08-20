package com.omegabook.fx.screens.catalog;

import java.math.BigDecimal;

/**
 * Đọc số và chữ người dùng gõ ở các biểu mẫu Danh mục (không phụ thuộc giao diện, kiểm thử được). Số thập phân nhận cả
 * dấu phẩy ({@code 10,5}); số nguyên bỏ khoảng trắng.
 */
public final class Inputs {

	private Inputs() {
	}

	/** Số thập phân ({@code 5}, {@code 10.5}, {@code 10,5}, {@code 30%}), {@code null} nếu trống hoặc sai. */
	public static Double decimal(String text) {
		if (text == null) {
			return null;
		}
		String value = text.trim().replace(" ", "").replace(" ", "").replace("%", "");
		if (value.isEmpty()) {
			return null;
		}
		if (value.indexOf(',') >= 0 && value.indexOf('.') < 0) {
			value = value.replace(',', '.');
		}
		try {
			double number = Double.parseDouble(value);
			return Double.isFinite(number) ? number : null;
		} catch (NumberFormatException e) {
			return null;
		}
	}

	/** Số nguyên, {@code null} nếu trống hoặc sai. */
	public static Integer integer(String text) {
		if (text == null) {
			return null;
		}
		String value = text.trim().replace(" ", "").replace(" ", "");
		if (value.isEmpty()) {
			return null;
		}
		try {
			return Integer.valueOf(value);
		} catch (NumberFormatException e) {
			return null;
		}
	}

	/** Chữ đã bỏ khoảng trắng hai đầu, {@code null} nếu trống. */
	public static String textOrNull(String text) {
		return text == null || text.isBlank() ? null : text.trim();
	}

	/** Chữ đã bỏ khoảng trắng hai đầu, rỗng nếu {@code null}. */
	public static String text(String text) {
		return text == null ? "" : text.trim();
	}

	/** Số dạng "131400" thay vì "131400.0", "10.5" thay vì "10.50" (để sửa lại cho dễ). */
	public static String plain(double value) {
		return BigDecimal.valueOf(value).stripTrailingZeros().toPlainString();
	}

	/** Số điện thoại bỏ mọi khoảng trắng (khách hàng gõ "0901 234 567"). */
	public static String phone(String text) {
		return text == null ? "" : text.replaceAll("\\s", "");
	}
}
