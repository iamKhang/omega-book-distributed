package com.omegabook.server.common;

/**
 * Tìm mã lớn nhất có tiền tố cho trước (để sinh mã kế tiếp) bằng điều kiện khoảng so theo byte, dùng được chỉ mục
 * {@code text_pattern_ops} (V9) cả khi tiền tố là tham số của câu lệnh đã chuẩn bị.
 * <p>
 * {@code id LIKE 'HD15122026%' ORDER BY id DESC LIMIT 1} không dùng được chỉ mục B-tree khi CSDL dùng collation ICU
 * hoặc libc (README khuyên ICU vi-VN): PostgreSQL quét ngược cả khoá chính và lọc từng dòng, chậm dần theo số hoá đơn.
 * Thay bằng {@code id ~>=~ :prefix AND id ~<~ :upper ORDER BY id USING ~>~ LIMIT 1}: các toán tử {@code ~..~} so sánh
 * theo byte (không theo collation) đúng như chỉ mục {@code text_pattern_ops}, nên chỉ đọc một nhánh chỉ mục. Mã chỉ
 * gồm chữ in hoa ASCII và chữ số cùng độ dài phần số, nên thứ tự theo byte trùng thứ tự theo collation.
 */
public final class IdPrefixes {

	private IdPrefixes() {
	}

	/**
	 * Cận trên (không gồm) của mọi chuỗi bắt đầu bằng {@code prefix} khi so theo byte: tiền tố với ký tự cuối tăng
	 * thêm 1 (ví dụ "HD15122026" -> "HD15122027"). Chuỗi s thoả {@code prefix <= s < upperBound(prefix)} khi và chỉ
	 * khi s bắt đầu bằng {@code prefix}.
	 *
	 * @throws IllegalArgumentException nếu tiền tố rỗng hoặc ký tự cuối không phải ASCII in được
	 */
	public static String upperBound(String prefix) {
		if (prefix == null || prefix.isEmpty()) {
			throw new IllegalArgumentException("Tiền tố mã không được rỗng");
		}
		char last = prefix.charAt(prefix.length() - 1);
		if (last < 0x20 || last >= 0x7E) {
			throw new IllegalArgumentException("Tiền tố mã phải kết thúc bằng ký tự ASCII: " + prefix);
		}
		return prefix.substring(0, prefix.length() - 1) + (char) (last + 1);
	}
}
