package com.omegabook.server.common;

import java.text.Normalizer;
import java.util.Locale;

/**
 * Chuẩn hoá chuỗi người dùng nhập trước khi tìm kiếm/tra cứu.
 * <p>
 * SQL Server cũ dùng collation không phân biệt hoa thường nên mã gõ tay ("nv0200...", "sp1102...") vẫn khớp.
 * PostgreSQL so sánh phân biệt hoa thường, mà mọi mã do hệ thống sinh đều là chữ hoa ASCII, nên mã người dùng
 * gõ/quét được đưa về chữ hoa ngay ở đầu vào dịch vụ ({@link #normalizeId}).
 * <p>
 * Tiếng Việt có hai cách mã hoá: dựng sẵn (NFC, "ệ" là một kí tự) và tổ hợp (NFD, "e" + dấu mũ + dấu nặng), tuỳ bộ
 * gõ. Chuỗi tìm kiếm được đưa về NFC ({@link #nfc}) để khớp với dữ liệu đã lưu.
 * <p>
 * Không có bản gấp chữ (bỏ dấu, chữ thường) trong Java: mọi ô tìm kiếm, kể cả danh sách nhỏ, gấp chữ bằng hàm
 * {@code omega_fold} của CSDL ({@link Likes}), để chỉ có MỘT cách gấp (unaccent còn đổi Ð, Œ, ß, Ł, Ø... mà bản Java
 * cũ không đổi).
 */
public final class Texts {

	private Texts() {
	}

	/** @return chuỗi ở dạng NFC; {@code null} giữ nguyên */
	public static String nfc(String text) {
		if (text == null || Normalizer.isNormalized(text, Normalizer.Form.NFC)) {
			return text;
		}
		return Normalizer.normalize(text, Normalizer.Form.NFC);
	}

	/** Mã người dùng gõ/quét: bỏ khoảng trắng hai đầu, chữ hoa. {@code null} giữ nguyên. */
	public static String normalizeId(String id) {
		return id == null ? null : id.trim().toUpperCase(Locale.ROOT);
	}
}
