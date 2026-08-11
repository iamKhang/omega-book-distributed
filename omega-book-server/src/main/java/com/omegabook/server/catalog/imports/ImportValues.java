package com.omegabook.server.catalog.imports;

import java.math.BigDecimal;
import java.text.Normalizer;
import java.util.Locale;
import java.util.Set;
import java.util.function.Function;
import java.util.regex.Pattern;

/**
 * Đọc giá trị một ô (đã đổi thành chữ, xem {@link CellValues}) của file nhập. Sai thì ném
 * {@link IllegalArgumentException} kèm thông báo tiếng Việt (không nhắc tên cột: thông báo gắn với ô).
 */
final class ImportValues {

	/** Thuế suất GTGT được nhận (Luật thuế GTGT: 0, 5, 10; 8 là mức giảm tạm thời). */
	static final Set<Integer> VAT_RATES = Set.of(0, 5, 8, 10);

	private static final Pattern COMBINING_MARKS = Pattern.compile("\\p{M}+");
	private static final Pattern PRICE_SEPARATORS = Pattern.compile("[.,\\s\\u00A0'’]");
	private static final Pattern CURRENCY = Pattern.compile("(vnđ|vnd|đồng|dong|đ|₫|d)$",
			Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
	private static final Pattern DIGITS = Pattern.compile("\\d+");
	/** Số có phân cách hàng nghìn: 120.000, 1,200,000, 120 000. */
	private static final Pattern GROUPED = Pattern.compile("\\d{1,3}(?:([.,\\s\\u00A0'’])\\d{3})(?:\\1\\d{3})*");
	/** Chấm phân cách hàng nghìn, có thể kèm phần lẻ sau dấu phẩy: 1.200, 12.500,5. */
	private static final Pattern THOUSANDS_DOT = Pattern.compile("[1-9]\\d{0,2}(?:\\.\\d{3})+(?:,\\d+)?");
	/** Phẩy thập phân: 12,5. */
	private static final Pattern DECIMAL_COMMA = Pattern.compile("\\d+,\\d+");
	/** Số nguyên hoặc chấm thập phân không phải nhóm ba chữ số: 250, 12.5, 0.500. */
	private static final Pattern DECIMAL_DOT = Pattern.compile("\\d+(?:\\.\\d+)?");
	private static final Pattern WEIGHT_UNIT = Pattern.compile("\\s*(gam|gram|gr|g)$",
			Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
	/** Giá tối đa 12 chữ số (dưới một nghìn tỉ đồng): số dài hơn chắc chắn là gõ nhầm. */
	private static final int MAX_PRICE_DIGITS = 12;

	private ImportValues() {
	}

	/**
	 * Giá (đồng): ô số (phải là số nguyên), hoặc chữ như "120.000", "120,000", "120.000đ", "120 000 VNĐ": bỏ dấu
	 * chấm, dấu phẩy, khoảng trắng, đơn vị tiền rồi phải còn lại một số nguyên lớn hơn 0.
	 *
	 * @param numericCell ô kiểu số của Excel (khi đó dấu chấm là dấu thập phân, không phải phân cách hàng nghìn)
	 */
	static long price(String text, boolean numericCell) {
		String value = text.trim();
		String digits = null;
		if (numericCell) {
			try {
				BigDecimal number = new BigDecimal(value).stripTrailingZeros();
				if (number.scale() > 0) {
					throw new IllegalArgumentException("Giá phải là số nguyên đồng (đang là " + value + ")");
				}
				digits = number.toPlainString();
			} catch (NumberFormatException e) {
				// Ô số định dạng lạ (phần trăm...): đọc như chữ
			}
		}
		if (digits == null) {
			value = CURRENCY.matcher(value).replaceFirst("").trim();
			// Dấu chấm, phẩy, khoảng trắng chỉ được là dấu phân cách hàng nghìn ("12.5" không phải 125 đồng)
			if (!DIGITS.matcher(value).matches() && !GROUPED.matcher(value).matches()) {
				throw new IllegalArgumentException("Giá phải là số nguyên đồng, ví dụ 120000 hoặc 120.000 (đang là \""
						+ text.trim() + "\")");
			}
			digits = PRICE_SEPARATORS.matcher(value).replaceAll("");
		}
		if (digits.isEmpty() || !DIGITS.matcher(digits).matches()) {
			throw new IllegalArgumentException("Giá phải là số nguyên đồng, ví dụ 120000 hoặc 120.000 (đang là \""
					+ text.trim() + "\")");
		}
		digits = digits.replaceFirst("^0+(?=\\d)", "");
		if (digits.length() > MAX_PRICE_DIGITS) {
			throw new IllegalArgumentException("Giá quá lớn: " + text.trim());
		}
		long price = Long.parseLong(digits);
		if (price <= 0) {
			throw new IllegalArgumentException("Giá phải lớn hơn 0");
		}
		return price;
	}

	/** Thuế suất VAT: 0, 5, 8 hoặc 10 (ô số, chữ "10" hoặc "10%"). */
	static int vat(String text) {
		String value = text.trim().replace("%", "").replace(',', '.').trim();
		BigDecimal number;
		try {
			number = new BigDecimal(value);
		} catch (NumberFormatException e) {
			throw new IllegalArgumentException("VAT phải là 0, 5, 8 hoặc 10 (đang là \"" + text.trim() + "\")");
		}
		BigDecimal stripped = number.stripTrailingZeros();
		if (stripped.scale() > 0 || !VAT_RATES.contains(stripped.intValue())) {
			throw new IllegalArgumentException("VAT phải là 0, 5, 8 hoặc 10 (đang là \"" + text.trim() + "\")");
		}
		return stripped.intValue();
	}

	/** Số nguyên (ô số không có phần lẻ, hoặc chữ chỉ gồm chữ số). */
	static int integer(String text) {
		String value = text.trim().replace(" ", "");
		BigDecimal number;
		try {
			number = new BigDecimal(value);
		} catch (NumberFormatException e) {
			throw new IllegalArgumentException("Phải là số nguyên (đang là \"" + text.trim() + "\")");
		}
		BigDecimal stripped = number.stripTrailingZeros();
		if (stripped.scale() > 0) {
			throw new IllegalArgumentException("Phải là số nguyên (đang là " + text.trim() + ")");
		}
		try {
			return stripped.intValueExact();
		} catch (ArithmeticException e) {
			throw new IllegalArgumentException("Số quá lớn: " + text.trim());
		}
	}

	/** Như {@link #positiveDecimal(String, boolean)} với ô chữ. */
	static double positiveDecimal(String text) {
		return positiveDecimal(text, false);
	}

	/**
	 * Số dương, được có phần lẻ, có thể kèm đơn vị "g". Ô số: dấu chấm là dấu thập phân. Ô chữ theo cách viết Việt Nam
	 * như cột giá: dấu chấm có đúng ba chữ số theo sau là phân cách hàng nghìn ("1.200" là 1200), dấu phẩy là dấu thập
	 * phân ("12,5", "1.200,5"); một dấu chấm không theo sau bởi đúng ba chữ số cũng là dấu thập phân ("12.5"). Cách viết
	 * khác ("1,200.5", "1.2.3") báo lỗi thay vì đoán.
	 */
	static double positiveDecimal(String text, boolean numericCell) {
		String value = WEIGHT_UNIT.matcher(text.trim()).replaceFirst("").trim().replaceAll("[\\s\\u00A0]", "");
		if (!numericCell) {
			if (THOUSANDS_DOT.matcher(value).matches()) {
				value = value.replace(".", "").replace(',', '.');
			} else if (DECIMAL_COMMA.matcher(value).matches()) {
				value = value.replace(',', '.');
			} else if (!DECIMAL_DOT.matcher(value).matches()) {
				throw new IllegalArgumentException("Phải là số, ví dụ 250, 12,5 hoặc 1.200 (đang là \"" + text.trim()
						+ "\")");
			}
		}
		double number;
		try {
			number = new BigDecimal(value).doubleValue();
		} catch (NumberFormatException e) {
			throw new IllegalArgumentException("Phải là số (đang là \"" + text.trim() + "\")");
		}
		if (!(number > 0) || Double.isInfinite(number)) {
			throw new IllegalArgumentException("Phải lớn hơn 0");
		}
		return number;
	}

	/**
	 * Một giá trị trong danh sách chọn, so theo tên hiển thị không phân biệt hoa thường và dấu (cũng nhận tên hằng
	 * như {@code LITERATURE}).
	 */
	static <E extends Enum<E>> E choice(String text, E[] values, Function<E, String> displayName) {
		String folded = key(text);
		for (E value : values) {
			if (key(displayName.apply(value)).equals(folded) || value.name().equalsIgnoreCase(text.trim())) {
				return value;
			}
		}
		StringBuilder allowed = new StringBuilder();
		for (E value : values) {
			if (!allowed.isEmpty()) {
				allowed.append(", ");
			}
			allowed.append(displayName.apply(value));
		}
		throw new IllegalArgumentException("\"" + text.trim() + "\" không có trong danh sách: " + allowed);
	}

	/** Loại bìa: trống hoặc "Bìa mềm" là bìa mềm, "Bìa cứng" là bìa cứng. */
	static boolean hardCover(String text) {
		if (text == null || text.isBlank()) {
			return false;
		}
		String folded = key(text);
		if (folded.equals("bia mem") || folded.equals("mem")) {
			return false;
		}
		if (folded.equals("bia cung") || folded.equals("cung")) {
			return true;
		}
		throw new IllegalArgumentException("Loại bìa là \"Bìa mềm\" hoặc \"Bìa cứng\" (đang là \"" + text.trim() + "\")");
	}

	/**
	 * Khoá so sánh với từ vựng CỐ ĐỊNH của file mẫu (tiêu đề cột, tên sheet, tên hiển thị của các danh sách chọn
	 * trong code): bỏ dấu, "đ" thành "d", chữ thường, gộp khoảng trắng. Không dùng cho dữ liệu trong CSDL (tên thương
	 * hiệu, tên sản phẩm): những thứ đó so bằng {@code omega_name_key} của CSDL (xem {@code Texts}).
	 */
	static String key(String text) {
		String withoutMarks = COMBINING_MARKS.matcher(Normalizer.normalize(text, Normalizer.Form.NFD)).replaceAll("");
		return withoutMarks.replace('đ', 'd').replace('Đ', 'd').toLowerCase(Locale.ROOT).trim().replaceAll("\\s+",
				" ");
	}

}
