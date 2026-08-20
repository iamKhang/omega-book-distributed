package com.omegabook.fx.view;

import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/**
 * Điều kiện tìm của danh sách, chụp lại trên luồng JavaFX lúc bắt đầu tìm, nên đọc được an toàn trên luồng nền:
 * chữ tìm và giá trị của từng bộ lọc.
 */
public final class ListQuery {

	public static final ListQuery EMPTY = new ListQuery(null, Map.of());

	private final String text;
	private final Map<Filter, Object> values;

	private ListQuery(String text, Map<Filter, Object> values) {
		this.text = text;
		this.values = values;
	}

	static ListQuery capture(String text, List<Filter> filters) {
		Map<Filter, Object> values = new IdentityHashMap<>();
		for (Filter filter : filters) {
			values.put(filter, filter.value());
		}
		String trimmed = text == null ? null : text.trim();
		return new ListQuery(trimmed == null || trimmed.isEmpty() ? null : trimmed, values);
	}

	/** Chữ tìm (đã bỏ khoảng trắng hai đầu), {@code null} nếu trống. */
	public String text() {
		return text;
	}

	@SuppressWarnings("unchecked")
	public <V> V value(FilterChip<V> chip) {
		return (V) values.get(chip);
	}

	/** Giá trị đã chụp của một bộ lọc tự viết (không phải {@link FilterChip}, {@link DateRangeFilter}). */
	public Object value(Filter filter) {
		return values.get(filter);
	}

	public DateRangeFilter.Range range(DateRangeFilter filter) {
		Object value = values.get(filter);
		return value instanceof DateRangeFilter.Range range ? range : DateRangeFilter.Range.ALL;
	}

	/** Có điều kiện nào khác mặc định không (để chọn lời nhắn khi danh sách rỗng). */
	public boolean filtered() {
		if (text != null) {
			return true;
		}
		return values.entrySet().stream().anyMatch(e -> e.getValue() != null
				&& !(e.getValue() instanceof DateRangeFilter.Range r && r.equals(DateRangeFilter.Range.ALL)));
	}
}
