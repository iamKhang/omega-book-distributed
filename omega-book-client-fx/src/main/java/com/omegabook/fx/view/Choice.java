package com.omegabook.fx.view;

import java.util.ArrayList;
import java.util.List;

import com.omegabook.client.format.Formats;

/** Một lựa chọn: hiển thị {@code label}, mang theo {@code value} ({@code null}: "Tất cả"). */
public record Choice<V>(String label, V value) {

	public static <V> Choice<V> all(String label) {
		return new Choice<>(label, null);
	}

	/** Các giá trị enum với tên tiếng Việt; có dòng {@code allLabel} ({@code null}) ở đầu nếu khác {@code null}. */
	@SafeVarargs
	public static <E extends Enum<E>> List<Choice<E>> ofEnum(String allLabel, E... values) {
		List<Choice<E>> result = new ArrayList<>();
		if (allLabel != null) {
			result.add(all(allLabel));
		}
		for (E value : values) {
			result.add(new Choice<>(Formats.label(value), value));
		}
		return result;
	}

	@Override
	public String toString() {
		return label;
	}
}
