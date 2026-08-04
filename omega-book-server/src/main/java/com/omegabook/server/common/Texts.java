package com.omegabook.server.common;

import java.text.Normalizer;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Chuẩn hoá chuỗi người dùng nhập trước khi tìm kiếm/tra cứu.
 * <p>
 * SQL Server cũ dùng collation không phân biệt hoa thường nên mã gõ tay ("nv0200...", "sp1102...") vẫn khớp.
 * PostgreSQL so sánh phân biệt hoa thường, mà mọi mã do hệ thống sinh đều là chữ hoa ASCII, nên mã người dùng
 * gõ/quét được đưa về chữ hoa ngay ở đầu vào dịch vụ ({@link #normalizeId}).
 * <p>
 * Tiếng Việt có hai cách mã hoá: dựng sẵn (NFC, "ệ" là một kí tự) và tổ hợp (NFD, "e" + dấu mũ + dấu nặng), tuỳ bộ
 * gõ. Chuỗi tìm kiếm được đưa về NFC ({@link #nfc}) để khớp với dữ liệu đã lưu.
 */
public final class Texts {

	private static final Pattern COMBINING_MARKS = Pattern.compile("\\p{M}+");

	private Texts() {
	}

	/** @return chuỗi ở dạng NFC; {@code null} giữ nguyên */
	public static String nfc(String text) {
		if (text == null || Normalizer.isNormalized(text, Normalizer.Form.NFC)) {
			return text;
		}
		return Normalizer.normalize(text, Normalizer.Form.NFC);
	}

	/**
	 * Gấp chữ để so khớp trong bộ nhớ, giống hàm {@code omega_fold} của CSDL với chữ tiếng Việt: bỏ dấu, "đ"/"Đ"
	 * thành "d", chữ thường. Dùng cho các danh sách nhỏ lọc ngay trên server (thương hiệu, nhà cung cấp).
	 */
	public static String fold(String text) {
		if (text == null) {
			return null;
		}
		String withoutMarks = COMBINING_MARKS.matcher(Normalizer.normalize(text, Normalizer.Form.NFD)).replaceAll("");
		return withoutMarks.replace('đ', 'd').replace('Đ', 'd').toLowerCase(Locale.ROOT);
	}

	/** Mã người dùng gõ/quét: bỏ khoảng trắng hai đầu, chữ hoa. {@code null} giữ nguyên. */
	public static String normalizeId(String id) {
		return id == null ? null : id.trim().toUpperCase(Locale.ROOT);
	}
}
