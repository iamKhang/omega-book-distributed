package com.omegabook.common.catalog;

import java.text.Normalizer;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Kiểm tra và chuẩn hoá ISBN, mã vạch của sản phẩm. Dùng chung cho form nhập tay (server kiểm tra khi thêm, sửa) và
 * chức năng nhập từ Excel, để hai đường cùng một quy tắc.
 * <ul>
 * <li>ISBN: ISBN-10 (số kiểm tra mod 11, có thể là {@code X}) hoặc ISBN-13 (bắt đầu bằng 978/979, số kiểm tra mod
 * 10). ISBN-10 được đổi sang ISBN-13 (thêm 978, tính lại số kiểm tra), nên CSDL chỉ lưu ISBN-13.</li>
 * <li>Mã vạch: GTIN 8, 12, 13 hoặc 14 chữ số (EAN-8, UPC-A, EAN-13, GTIN-14) đúng số kiểm tra. Sách Việt Nam có thể
 * mang mã GS1 đầu 893 khác ISBN; mã vạch 978/979 trùng ISBN của chính sản phẩm đó là bình thường.</li>
 * </ul>
 * Trước khi kiểm tra: bỏ khoảng trắng, dấu gạch nối; chữ số toàn chiều (９７８) đổi về chữ số thường.
 */
public final class ProductCodes {

	/** Độ dài cột ISBN trong CSDL (luôn lưu ISBN-13). */
	public static final int ISBN_LENGTH = 13;
	/** Độ dài tối đa cột mã vạch trong CSDL (GTIN-14). */
	public static final int BARCODE_MAX_LENGTH = 14;

	private static final Pattern SEPARATORS = Pattern.compile("[\\s\\u00A0\\-\\u2010\\u2011\\u2012\\u2013\\u2014]+");
	private static final Pattern ISBN_LABEL = Pattern.compile("^ISBN(?:1[03])?:?");
	private static final Pattern DIGITS = Pattern.compile("\\d+");
	private static final Pattern ISBN10 = Pattern.compile("\\d{9}[\\dX]");

	private ProductCodes() {
	}

	/**
	 * Chuẩn hoá ISBN người dùng nhập.
	 *
	 * @return ISBN-13 (chỉ gồm chữ số), {@code null} nếu bỏ trống
	 * @throws IllegalArgumentException với thông báo tiếng Việt nếu ISBN sai
	 */
	public static String normalizeIsbn(String raw) {
		String code = clean(raw);
		if (code == null) {
			return null;
		}
		code = ISBN_LABEL.matcher(code).replaceFirst("");
		if (code.isEmpty()) {
			throw new IllegalArgumentException("Chưa nhập số ISBN");
		}
		if (code.length() == 10 && ISBN10.matcher(code).matches()) {
			if (!isbn10CheckValid(code)) {
				throw new IllegalArgumentException("ISBN-10 " + code + " sai số kiểm tra");
			}
			return isbn10To13(code);
		}
		if (!DIGITS.matcher(code).matches()) {
			throw new IllegalArgumentException("ISBN chỉ gồm chữ số (ISBN-10 có thể kết thúc bằng X)");
		}
		if (code.length() != 13) {
			throw new IllegalArgumentException("ISBN phải có 10 hoặc 13 chữ số (đang có " + code.length() + ")");
		}
		if (!code.startsWith("978") && !code.startsWith("979")) {
			throw new IllegalArgumentException("ISBN-13 phải bắt đầu bằng 978 hoặc 979"
					+ (gtinCheckValid(code) ? " (mã này là mã vạch, hãy nhập vào ô mã vạch)" : ""));
		}
		if (!gtinCheckValid(code)) {
			throw new IllegalArgumentException("ISBN " + code + " sai số kiểm tra");
		}
		return code;
	}

	/**
	 * Chuẩn hoá mã vạch (GTIN) người dùng nhập hoặc quét.
	 *
	 * @return mã vạch chỉ gồm chữ số, {@code null} nếu bỏ trống
	 * @throws IllegalArgumentException với thông báo tiếng Việt nếu mã vạch sai
	 */
	public static String normalizeBarcode(String raw) {
		String code = clean(raw);
		if (code == null) {
			return null;
		}
		if (!DIGITS.matcher(code).matches()) {
			throw new IllegalArgumentException("Mã vạch chỉ gồm chữ số");
		}
		int length = code.length();
		if (length != 8 && length != 12 && length != 13 && length != 14) {
			throw new IllegalArgumentException(
					"Mã vạch phải có 8, 12, 13 hoặc 14 chữ số (đang có " + length + ")");
		}
		if (!gtinCheckValid(code)) {
			throw new IllegalArgumentException("Mã vạch " + code + " sai số kiểm tra");
		}
		return code;
	}

	/**
	 * Mã quét/gõ ở quầy hoặc ô tìm kiếm có thể là ISBN (kể cả ISBN-10) hay mã vạch.
	 *
	 * @return ISBN-13 tương ứng nếu chuỗi là ISBN hợp lệ, ngược lại {@code null} (không ném lỗi)
	 */
	public static String isbnOrNull(String raw) {
		try {
			return normalizeIsbn(raw);
		} catch (IllegalArgumentException e) {
			return null;
		}
	}

	/** @return mã vạch hợp lệ đã chuẩn hoá, ngược lại {@code null} (không ném lỗi) */
	public static String barcodeOrNull(String raw) {
		try {
			return normalizeBarcode(raw);
		} catch (IllegalArgumentException e) {
			return null;
		}
	}

	/** Đổi ISBN-10 (đã đúng định dạng) sang ISBN-13: thêm 978 và tính lại số kiểm tra. */
	public static String isbn10To13(String isbn10) {
		String body = "978" + isbn10.substring(0, 9);
		return body + gtinCheckDigit(body);
	}

	/** Số kiểm tra mod 11 của ISBN-10: tổng chữ số nhân trọng số 10..1 chia hết cho 11 ({@code X} = 10). */
	static boolean isbn10CheckValid(String isbn10) {
		int sum = 0;
		for (int i = 0; i < 10; i++) {
			char c = isbn10.charAt(i);
			int value = c == 'X' ? 10 : c - '0';
			sum += value * (10 - i);
		}
		return sum % 11 == 0;
	}

	/** Số kiểm tra GTIN (EAN-8/UPC-A/EAN-13/GTIN-14, cũng là ISBN-13): mod 10, trọng số 3 và 1 từ phải sang. */
	public static boolean gtinCheckValid(String digits) {
		return digits.length() >= 2
				&& gtinCheckDigit(digits.substring(0, digits.length() - 1)) == digits.charAt(digits.length() - 1) - '0';
	}

	private static int gtinCheckDigit(String body) {
		int sum = 0;
		for (int i = 0; i < body.length(); i++) {
			int digit = body.charAt(body.length() - 1 - i) - '0';
			sum += digit * (i % 2 == 0 ? 3 : 1);
		}
		return (10 - sum % 10) % 10;
	}

	/** Bỏ khoảng trắng, dấu gạch; đổi chữ số toàn chiều; chữ hoa. Rỗng thì trả {@code null}. */
	private static String clean(String raw) {
		if (raw == null) {
			return null;
		}
		String code = SEPARATORS.matcher(Normalizer.normalize(raw, Normalizer.Form.NFKC)).replaceAll("")
				.toUpperCase(Locale.ROOT);
		return code.isEmpty() ? null : code;
	}
}
