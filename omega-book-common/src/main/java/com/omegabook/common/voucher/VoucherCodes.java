package com.omegabook.common.voucher;

import java.util.Locale;
import java.util.random.RandomGenerator;

import com.omegabook.common.enums.VoucherCodeSource;

/**
 * Định dạng mã voucher, dùng chung cho server (sinh, kiểm tra, che mã) và client (kiểm tra khi gõ, hiển thị). Xem
 * {@code docs/nghiep-vu-voucher.md} mục 2.3, 3.3.
 * <ul>
 * <li>Bảng 31 kí tự {@value #ALPHABET}: bỏ 0, O, 1, I, L dễ nhầm. Mã không phân biệt hoa thường; dấu cách, gạch nối
 * bị bỏ khi nhập ({@link #normalize}). CSDL lưu dạng đã chuẩn hoá.</li>
 * <li>Mã sinh tự động = tiền tố của đợt (0..6 kí tự trong bảng) + 8 kí tự ngẫu nhiên + 1 kí tự kiểm tra
 * {@link #checkChar}: tổng có trọng số theo vị trí (1, 2, 3, ...) chia lấy dư cho 31. Vì 31 là số nguyên tố và mã
 * ngắn hơn 31 kí tự, mọi lỗi gõ sai một kí tự và mọi lỗi đảo hai kí tự kề nhau (kể cả kí tự kiểm tra) đều làm sai kí
 * tự kiểm tra.</li>
 * <li>Mã nhập từ đối tác: chữ A-Z, số 0-9, dài 4..20 kí tự, không có kí tự kiểm tra.</li>
 * <li>Không mã nào bắt đầu bằng {@code SP} + chữ số: màn hình Bán hàng hiểu chuỗi đó là mã sản phẩm.</li>
 * </ul>
 * Kiểm tra ở client ({@link #checkInput}): chỉ chặn chuỗi không thể là mã (kí tự lạ, độ dài, dạng mã sản phẩm). Chuỗi
 * trông như mã sinh tự động mà sai kí tự kiểm tra chỉ được cảnh báo "có thể gõ sai" và vẫn gửi server, vì mã của đối
 * tác có thể trùng dạng đó.
 */
public final class VoucherCodes {

	/** Bảng kí tự của mã sinh tự động (31 kí tự). */
	public static final String ALPHABET = "23456789ABCDEFGHJKMNPQRSTUVWXYZ";
	/** Số kí tự ngẫu nhiên của mã sinh tự động. */
	public static final int RANDOM_LENGTH = 8;
	public static final int MAX_PREFIX_LENGTH = 6;
	public static final int MIN_GENERATED_LENGTH = RANDOM_LENGTH + 1;
	public static final int MAX_GENERATED_LENGTH = MAX_PREFIX_LENGTH + RANDOM_LENGTH + 1;
	public static final int MIN_IMPORTED_LENGTH = 4;
	public static final int MAX_IMPORTED_LENGTH = 20;
	/** Độ dài tối đa của mã đã chuẩn hoá (cột {@code VoucherCode.code}). */
	public static final int MAX_LENGTH = MAX_IMPORTED_LENGTH;

	private static final int BASE = ALPHABET.length();
	/** Số kí tự cuối (2 kí tự ngẫu nhiên cuối + kí tự kiểm tra) còn thấy khi che mã sinh tự động. */
	private static final int VISIBLE_TAIL = 3;
	private static final int GROUP = 4;

	private VoucherCodes() {
	}

	/** Kết quả kiểm tra chuỗi người dùng gõ vào ô voucher (ở client, trước khi gửi server). */
	public enum InputCheck {
		EMPTY("Chưa nhập mã voucher", false),
		/** Kí tự lạ hoặc độ dài sai: không thể là mã voucher. */
		INVALID("Mã voucher chỉ gồm chữ và số, dài từ 4 đến 20 kí tự", false),
		/** Bắt đầu bằng SP và chữ số: đó là mã sản phẩm. */
		PRODUCT_CODE("Chuỗi bắt đầu bằng SP và chữ số là mã sản phẩm, không phải mã voucher", false),
		/** Trông như mã sinh tự động nhưng sai kí tự kiểm tra: cảnh báo, vẫn gửi (có thể là mã của đối tác). */
		PROBABLY_MISTYPED("Mã có thể bị gõ sai, hãy kiểm tra lại từng kí tự", true),
		VALID("", true);

		private final String message;
		private final boolean sendable;

		InputCheck(String message, boolean sendable) {
			this.message = message;
			this.sendable = sendable;
		}

		/** Thông báo cho thu ngân (rỗng khi hợp lệ). */
		public String message() {
			return message;
		}

		/** Gửi lên server được ({@link #VALID} hoặc chỉ cảnh báo {@link #PROBABLY_MISTYPED}). */
		public boolean sendable() {
			return sendable;
		}
	}

	// ---------------------------------------------------------------- chuẩn hoá, kiểm tra

	/**
	 * Dạng chuẩn của mã: chữ hoa, bỏ mọi khoảng trắng và gạch nối. {@code null} giữ nguyên. Không bỏ kí tự lạ khác
	 * (để kiểm tra định dạng báo sai).
	 */
	public static String normalize(String input) {
		if (input == null) {
			return null;
		}
		StringBuilder result = new StringBuilder(input.length());
		for (int i = 0; i < input.length(); i++) {
			char c = input.charAt(i);
			if (Character.isWhitespace(c) || Character.isSpaceChar(c) || isDash(c)) {
				continue;
			}
			result.append(c);
		}
		return result.toString().toUpperCase(Locale.ROOT);
	}

	/** Gạch nối và các kí tự gạch ngang Unicode hay gặp khi dán từ văn bản. */
	private static boolean isDash(char c) {
		return c == '-' || c >= '\u2010' && c <= '\u2014' || c == '\u2212';
	}

	/** Giá trị của kí tự trong bảng 31 kí tự, -1 nếu không thuộc bảng. */
	public static int value(char c) {
		return ALPHABET.indexOf(c);
	}

	/** Mọi kí tự đều thuộc bảng 31 kí tự (chuỗi rỗng: đúng). */
	public static boolean inAlphabet(CharSequence text) {
		for (int i = 0; i < text.length(); i++) {
			if (value(text.charAt(i)) < 0) {
				return false;
			}
		}
		return true;
	}

	/**
	 * Kí tự kiểm tra của phần thân mã (tiền tố + phần ngẫu nhiên): {@code ALPHABET[Σ (i+1)·value(c_i) mod 31]}.
	 *
	 * @throws IllegalArgumentException thân mã có kí tự ngoài bảng
	 */
	public static char checkChar(CharSequence body) {
		int sum = 0;
		for (int i = 0; i < body.length(); i++) {
			int value = value(body.charAt(i));
			if (value < 0) {
				throw new IllegalArgumentException("Kí tự '" + body.charAt(i) + "' không thuộc bảng kí tự của mã");
			}
			sum = (sum + (i + 1) * value) % BASE;
		}
		return ALPHABET.charAt(sum);
	}

	/** Có dạng mã sinh tự động (chỉ kí tự trong bảng, dài 9..15), chưa xét kí tự kiểm tra. */
	public static boolean looksGenerated(String code) {
		String normalized = normalize(code);
		return normalized != null && normalized.length() >= MIN_GENERATED_LENGTH
				&& normalized.length() <= MAX_GENERATED_LENGTH && inAlphabet(normalized);
	}

	/** Mã sinh tự động hợp lệ: chỉ kí tự trong bảng, dài 9..15, đúng kí tự kiểm tra. */
	public static boolean isWellFormed(String code) {
		if (!looksGenerated(code)) {
			return false;
		}
		String normalized = normalize(code);
		int last = normalized.length() - 1;
		return checkChar(normalized.substring(0, last)) == normalized.charAt(last);
	}

	/** Bắt đầu bằng {@code SP} + chữ số (dạng mã sản phẩm), sau khi chuẩn hoá. */
	public static boolean startsWithProductPrefix(String code) {
		String normalized = normalize(code);
		return normalized != null && normalized.length() >= 3 && normalized.charAt(0) == 'S'
				&& normalized.charAt(1) == 'P' && normalized.charAt(2) >= '0' && normalized.charAt(2) <= '9';
	}

	/** Chỉ chữ A-Z và số 0-9. */
	private static boolean alphanumeric(String normalized) {
		for (int i = 0; i < normalized.length(); i++) {
			char c = normalized.charAt(i);
			if (!(c >= 'A' && c <= 'Z' || c >= '0' && c <= '9')) {
				return false;
			}
		}
		return true;
	}

	/**
	 * Chuỗi có thể là một mã voucher (sinh tự động hoặc của đối tác): sau khi chuẩn hoá chỉ gồm A-Z, 0-9, dài 4..20
	 * kí tự và không có dạng mã sản phẩm. Server coi chuỗi không đạt là sai định dạng.
	 */
	public static boolean isPossibleCode(String code) {
		String normalized = normalize(code);
		return normalized != null && normalized.length() >= MIN_IMPORTED_LENGTH
				&& normalized.length() <= MAX_IMPORTED_LENGTH && alphanumeric(normalized)
				&& !startsWithProductPrefix(normalized);
	}

	/** Mã của đối tác nhập được (cùng điều kiện với {@link #isPossibleCode}); kí tự kiểm tra không bắt buộc. */
	public static boolean isImportable(String code) {
		return isPossibleCode(code);
	}

	/**
	 * Lí do mã của đối tác không nhập được, {@code null} nếu nhập được.
	 */
	public static String importProblem(String code) {
		String normalized = normalize(code);
		if (normalized == null || normalized.isEmpty()) {
			return "Mã trống";
		}
		if (!alphanumeric(normalized)) {
			return "Mã chỉ được gồm chữ A-Z và số 0-9";
		}
		if (normalized.length() < MIN_IMPORTED_LENGTH || normalized.length() > MAX_IMPORTED_LENGTH) {
			return "Mã phải dài từ " + MIN_IMPORTED_LENGTH + " đến " + MAX_IMPORTED_LENGTH + " kí tự";
		}
		if (startsWithProductPrefix(normalized)) {
			return "Mã không được bắt đầu bằng SP và chữ số (dạng mã sản phẩm)";
		}
		return null;
	}

	/** Kiểm tra chuỗi thu ngân gõ, xem {@link InputCheck}. */
	public static InputCheck checkInput(String input) {
		String normalized = normalize(input);
		if (normalized == null || normalized.isEmpty()) {
			return InputCheck.EMPTY;
		}
		if (startsWithProductPrefix(normalized)) {
			return InputCheck.PRODUCT_CODE;
		}
		if (!isPossibleCode(normalized)) {
			return InputCheck.INVALID;
		}
		if (looksGenerated(normalized) && !isWellFormed(normalized)) {
			return InputCheck.PROBABLY_MISTYPED;
		}
		return InputCheck.VALID;
	}

	// ---------------------------------------------------------------- tiền tố, sinh mã

	/** Tiền tố đã chuẩn hoá; {@code null} thành chuỗi rỗng. */
	public static String normalizePrefix(String prefix) {
		return prefix == null ? "" : normalize(prefix);
	}

	/** Lí do tiền tố không dùng được, {@code null} nếu dùng được (tiền tố rỗng dùng được). */
	public static String prefixProblem(String prefix) {
		String normalized = normalizePrefix(prefix);
		if (normalized.length() > MAX_PREFIX_LENGTH) {
			return "Tiền tố tối đa " + MAX_PREFIX_LENGTH + " kí tự";
		}
		if (!inAlphabet(normalized)) {
			return "Tiền tố chỉ gồm chữ số 2-9 và chữ cái trừ I, L, O";
		}
		if (startsWithProductPrefix(normalized)) {
			return "Tiền tố không được bắt đầu bằng SP và chữ số (dạng mã sản phẩm)";
		}
		return null;
	}

	public static boolean isValidPrefix(String prefix) {
		return prefixProblem(prefix) == null;
	}

	/**
	 * Sinh một mã đã chuẩn hoá: tiền tố + 8 kí tự ngẫu nhiên + kí tự kiểm tra. Mã rơi vào dạng mã sản phẩm thì sinh
	 * lại. Server dùng {@link java.security.SecureRandom}; trùng với mã đã có thì server sinh mã khác.
	 *
	 * @throws IllegalArgumentException tiền tố không hợp lệ
	 */
	public static String generate(String prefix, RandomGenerator random) {
		String problem = prefixProblem(prefix);
		if (problem != null) {
			throw new IllegalArgumentException(problem);
		}
		String normalizedPrefix = normalizePrefix(prefix);
		StringBuilder body = new StringBuilder(MAX_GENERATED_LENGTH);
		while (true) {
			body.setLength(0);
			body.append(normalizedPrefix);
			for (int i = 0; i < RANDOM_LENGTH; i++) {
				body.append(ALPHABET.charAt(random.nextInt(BASE)));
			}
			String code = body.toString() + checkChar(body);
			if (!startsWithProductPrefix(code)) {
				return code;
			}
		}
	}

	// ---------------------------------------------------------------- hiển thị

	/**
	 * Mã để hiển thị, đoán nguồn theo hình dạng: mã sinh tự động hợp lệ hiển thị theo tiền tố
	 * ({@code TET26-K7QM-8XPA-R}), mã khác chia nhóm 4 kí tự.
	 */
	public static String format(String code) {
		return format(code, isWellFormed(code) ? VoucherCodeSource.GENERATED : VoucherCodeSource.IMPORTED);
	}

	/**
	 * Mã để hiển thị. Mã sinh tự động: tiền tố, nhóm 4 + 4 kí tự ngẫu nhiên, kí tự kiểm tra, cách nhau bởi gạch nối
	 * ({@code TET26-K7QM-8XPA-R}; không tiền tố: {@code K7QM-8XPA-R}). Mã của đối tác: nhóm 4 kí tự
	 * ({@code ABCD-EFGH-12}). {@code null} giữ nguyên.
	 */
	public static String format(String code, VoucherCodeSource source) {
		if (code == null) {
			return null;
		}
		String normalized = normalize(code);
		if (source == VoucherCodeSource.GENERATED && looksGenerated(normalized)) {
			int prefixLength = normalized.length() - RANDOM_LENGTH - 1;
			StringBuilder result = new StringBuilder();
			if (prefixLength > 0) {
				result.append(normalized, 0, prefixLength).append('-');
			}
			result.append(normalized, prefixLength, prefixLength + GROUP).append('-')
					.append(normalized, prefixLength + GROUP, prefixLength + RANDOM_LENGTH).append('-')
					.append(normalized.charAt(normalized.length() - 1));
			return result.toString();
		}
		return groups(normalized);
	}

	/**
	 * Mã đã che, cho người không có quyền xem toàn bộ mã. Mã sinh tự động giữ tiền tố, 2 kí tự ngẫu nhiên cuối và kí
	 * tự kiểm tra ({@code TET26-****-**PA-R}); mã của đối tác giữ tối đa 4 kí tự cuối (không quá nửa mã).
	 */
	public static String mask(String code, VoucherCodeSource source) {
		if (code == null) {
			return null;
		}
		String normalized = normalize(code);
		if (source == VoucherCodeSource.GENERATED && looksGenerated(normalized)) {
			int prefixLength = normalized.length() - RANDOM_LENGTH - 1;
			StringBuilder hidden = new StringBuilder(normalized);
			for (int i = prefixLength; i < normalized.length() - VISIBLE_TAIL; i++) {
				hidden.setCharAt(i, '*');
			}
			return format(hidden.toString(), prefixLength);
		}
		int visible = Math.min(4, normalized.length() / 2);
		StringBuilder hidden = new StringBuilder(normalized);
		for (int i = 0; i < normalized.length() - visible; i++) {
			hidden.setCharAt(i, '*');
		}
		return groups(hidden.toString());
	}

	/** Định dạng kiểu mã sinh tự động cho chuỗi đã che (có '*', không qua kiểm tra bảng kí tự). */
	private static String format(String hidden, int prefixLength) {
		StringBuilder result = new StringBuilder();
		if (prefixLength > 0) {
			result.append(hidden, 0, prefixLength).append('-');
		}
		return result.append(hidden, prefixLength, prefixLength + GROUP).append('-')
				.append(hidden, prefixLength + GROUP, prefixLength + RANDOM_LENGTH).append('-')
				.append(hidden.charAt(hidden.length() - 1)).toString();
	}

	private static String groups(String text) {
		StringBuilder result = new StringBuilder(text.length() + text.length() / GROUP);
		for (int i = 0; i < text.length(); i++) {
			if (i > 0 && i % GROUP == 0) {
				result.append('-');
			}
			result.append(text.charAt(i));
		}
		return result.toString();
	}
}
