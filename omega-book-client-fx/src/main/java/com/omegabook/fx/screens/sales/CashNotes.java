package com.omegabook.fx.screens.sales;

import java.util.ArrayList;
import java.util.List;

import com.omegabook.client.format.Formats;
import com.omegabook.common.dto.cash.Denominations;

/**
 * Tiền khách đưa tính theo số tờ của từng mệnh giá VND (bảng thanh toán): tổng tiền, cách thối lại bằng ít tờ nhất,
 * phím tắt của từng mệnh giá.
 */
final class CashNotes {

	/** Mệnh giá, từ lớn tới nhỏ (500.000 … 500). */
	static final List<Integer> VALUES = Denominations.VALUES;

	private CashNotes() {
	}

	/** Tổng tiền của các số tờ (cùng thứ tự với {@link #VALUES}). */
	static double total(int[] counts) {
		double sum = 0;
		for (int i = 0; i < counts.length && i < VALUES.size(); i++) {
			sum += (double) VALUES.get(i) * counts[i];
		}
		return sum;
	}

	/**
	 * Cách thối lại bằng ít tờ nhất, ví dụ "1 × 20.000, 1 × 5.000"; chuỗi rỗng khi không phải thối. Phần lẻ dưới
	 * mệnh giá nhỏ nhất được ghi riêng ("còn lẻ 300 ₫").
	 */
	static String changeBreakdown(double change) {
		long rest = Math.round(change);
		if (rest <= 0) {
			return "";
		}
		List<String> parts = new ArrayList<>();
		for (int value : VALUES) {
			long count = rest / value;
			if (count > 0) {
				parts.add(count + " × " + Formats.number(value));
				rest -= count * value;
			}
		}
		String text = String.join(", ", parts);
		if (rest > 0) {
			text = text.isEmpty() ? "lẻ " + Formats.money(rest) : text + ", còn lẻ " + Formats.money(rest);
		}
		return text;
	}

	/** Chữ trên phím tắt của mệnh giá thứ {@code index}: Alt+1 … Alt+9, Alt+0 cho mệnh giá thứ 10. */
	static String shortcut(int index) {
		return index < 9 ? "Alt+" + (index + 1) : index == 9 ? "Alt+0" : "";
	}

	/** Vị trí mệnh giá của phím số (1..9, 0 là thứ 10); -1 nếu không có. */
	static int indexOfDigit(int digit) {
		int index = digit == 0 ? 9 : digit - 1;
		return index >= 0 && index < VALUES.size() ? index : -1;
	}
}
