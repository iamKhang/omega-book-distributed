package com.omegabook.server.common;

/**
 * Tạo mẫu cho LIKE từ chuỗi người dùng nhập. Các kí tự đặc biệt của SQL Server ({@code % _ [}) được
 * escape bằng {@link #ESCAPE} để tìm đúng nguyên văn.
 */
public final class Likes {

	public static final char ESCAPE = '\\';

	private Likes() {
	}

	public static String prefix(String text) {
		return escape(text) + "%";
	}

	public static String contains(String text) {
		return "%" + escape(text) + "%";
	}

	static String escape(String text) {
		StringBuilder result = new StringBuilder(text.length());
		for (char c : text.toCharArray()) {
			if (c == ESCAPE || c == '%' || c == '_' || c == '[') {
				result.append(ESCAPE);
			}
			result.append(c);
		}
		return result.toString();
	}
}
