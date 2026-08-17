package com.omegabook.client.api;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

/** Ghép query string, bỏ qua tham số rỗng hoặc {@code null}. */
final class QueryString {

	private final StringBuilder query = new StringBuilder();

	QueryString add(String name, Object value) {
		if (value == null) {
			return this;
		}
		String text = value instanceof Enum<?> constant ? constant.name() : value.toString();
		if (text.isBlank()) {
			return this;
		}
		query.append(query.isEmpty() ? '?' : '&').append(name).append('=').append(encode(text.trim()));
		return this;
	}

	String appendTo(String path) {
		return path + query;
	}

	/** Mã hóa một phần của URL (đường dẫn hoặc giá trị tham số); dấu cách thành {@code %20}. */
	static String encode(String value) {
		return URLEncoder.encode(value, StandardCharsets.UTF_8).replace("+", "%20");
	}
}
