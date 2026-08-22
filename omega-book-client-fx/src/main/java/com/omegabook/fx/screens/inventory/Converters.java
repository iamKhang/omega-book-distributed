package com.omegabook.fx.screens.inventory;

import com.omegabook.client.format.Formats;

import javafx.util.StringConverter;

/** Chuyển chữ ↔ giá trị cho các ô sửa trên bảng (số lượng, ghi chú). */
public final class Converters {

	/** Số nguyên (bỏ dấu ngăn hàng nghìn); ô trống là {@code null}. */
	public static final StringConverter<Integer> INTEGER = new StringConverter<>() {
		@Override
		public String toString(Integer value) {
			return value == null ? "" : Formats.number(value);
		}

		@Override
		public Integer fromString(String text) {
			return text == null || text.isBlank() ? null : Formats.parseInt(text);
		}
	};

	/** Chữ nguyên văn (ghi chú, nguyên nhân). */
	public static final StringConverter<String> TEXT = new StringConverter<>() {
		@Override
		public String toString(String value) {
			return value == null ? "" : value;
		}

		@Override
		public String fromString(String text) {
			return text == null ? "" : text;
		}
	};

	private Converters() {
	}
}
