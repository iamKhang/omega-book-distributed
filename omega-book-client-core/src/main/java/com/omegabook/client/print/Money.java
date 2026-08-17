package com.omegabook.client.print;

import java.text.NumberFormat;
import java.util.Locale;

/** Định dạng tiền Việt Nam, ví dụ {@code 190.000 ₫} (giống {@code FormatNumber.toVND} cũ). */
public final class Money {

	private static final Locale VIETNAM = Locale.of("vi", "VN");

	private Money() {
	}

	public static String vnd(double amount) {
		// NumberFormat không an toàn đa luồng nên tạo mới mỗi lần
		return NumberFormat.getCurrencyInstance(VIETNAM).format(amount);
	}
}
