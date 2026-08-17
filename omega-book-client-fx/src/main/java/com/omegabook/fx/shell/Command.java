package com.omegabook.fx.shell;

import java.text.Normalizer;
import java.util.Locale;

import org.kordamp.ikonli.Ikon;

/** Một lệnh của bảng lệnh Ctrl+K: mở màn hình hoặc làm một việc (đổi sáng/tối, đăng xuất). */
public record Command(String title, String group, Ikon icon, Runnable action) {

	/** Chữ dùng để tìm: bỏ dấu tiếng Việt, chữ thường ("Đơn đặt hàng" thành "don dat hang"). */
	public static String fold(String text) {
		if (text == null) {
			return "";
		}
		String noMarks = Normalizer.normalize(text, Normalizer.Form.NFD).replaceAll("\\p{M}+", "");
		return noMarks.replace('đ', 'd').replace('Đ', 'D').toLowerCase(Locale.ROOT).replaceAll("\\s+", " ").trim();
	}

	/**
	 * Khớp khi mọi từ của {@code query} có trong tên hoặc nhóm (không phân biệt dấu, hoa thường), ví dụ "nhap kho"
	 * khớp "Phiếu nhập kho", "dt" không khớp gì ngoài chữ có "dt".
	 */
	public boolean matches(String query) {
		String q = fold(query);
		if (q.isEmpty()) {
			return true;
		}
		String haystack = fold(title + " " + group);
		for (String word : q.split("\\s+")) {
			if (!haystack.contains(word)) {
				return false;
			}
		}
		return true;
	}

	/** Điểm để xếp: tên bắt đầu bằng chữ tìm lên trước. */
	int rank(String query) {
		String q = fold(query);
		String t = fold(title);
		return t.startsWith(q) ? 0 : t.contains(q) ? 1 : 2;
	}
}
