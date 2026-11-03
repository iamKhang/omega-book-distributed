package com.omegabook.documents;

/**
 * Đọc số tiền bằng chữ tiếng Việt cho dòng "Viết bằng chữ" của phiếu thu, phiếu chi, ví dụ 1.250.000 → "Một triệu hai
 * trăm năm mươi nghìn đồng", 1.005 → "Một nghìn không trăm lẻ năm đồng".
 */
public final class MoneyWords {

	private static final String[] DIGITS = { "không", "một", "hai", "ba", "bốn", "năm", "sáu", "bảy", "tám", "chín" };
	private static final String[] GROUPS = { "", " nghìn", " triệu" };

	private MoneyWords() {
	}

	/** Số tiền (đồng, không âm) bằng chữ, viết hoa chữ đầu, kết thúc bằng "đồng". */
	public static String vnd(long amount) {
		if (amount < 0) {
			throw new IllegalArgumentException("Số tiền âm: " + amount);
		}
		String words = amount == 0 ? DIGITS[0] : read(amount, true);
		return Character.toUpperCase(words.charAt(0)) + words.substring(1) + " đồng";
	}

	/** Đọc số dương; {@code leading}: không có nhóm nào đứng trước (không đọc "không trăm", "lẻ" ở đầu). */
	private static String read(long number, boolean leading) {
		long billions = number / 1_000_000_000L;
		long rest = number % 1_000_000_000L;
		StringBuilder out = new StringBuilder();
		if (billions > 0) {
			out.append(read(billions, leading)).append(" tỷ");
		}
		int[] groups = { (int) (rest / 1_000_000), (int) (rest / 1_000 % 1_000), (int) (rest % 1_000) };
		boolean before = billions > 0 || !leading;
		for (int i = 0; i < groups.length; i++) {
			if (groups[i] == 0) {
				continue;
			}
			if (!out.isEmpty()) {
				out.append(' ');
			}
			out.append(three(groups[i], before)).append(GROUPS[2 - i]);
			before = true;
		}
		return out.toString();
	}

	/** Một nhóm ba chữ số khác 0. */
	private static String three(int group, boolean full) {
		int hundreds = group / 100;
		int tens = group / 10 % 10;
		int units = group % 10;
		StringBuilder out = new StringBuilder();
		if (hundreds > 0 || full) {
			out.append(DIGITS[hundreds]).append(" trăm");
		}
		if (tens == 0) {
			if (units > 0 && !out.isEmpty()) {
				out.append(" lẻ");
			}
		} else if (tens == 1) {
			out.append(out.isEmpty() ? "" : " ").append("mười");
		} else {
			out.append(out.isEmpty() ? "" : " ").append(DIGITS[tens]).append(" mươi");
		}
		if (units > 0) {
			String unit;
			if (units == 1 && tens >= 2) {
				unit = "mốt";
			} else if (units == 5 && tens >= 1) {
				unit = "lăm";
			} else {
				unit = DIGITS[units];
			}
			out.append(out.isEmpty() ? "" : " ").append(unit);
		}
		return out.toString();
	}
}
