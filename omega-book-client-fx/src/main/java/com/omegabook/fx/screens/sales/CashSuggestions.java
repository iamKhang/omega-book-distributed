package com.omegabook.fx.screens.sales;

import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;

/**
 * Gợi ý số tiền khách đưa (nút bấm nhanh trong bảng thanh toán). Cùng cách tính với bản Swing: làm tròn tiền phải trả
 * lên từng mệnh giá {@code 1.000 … 500.000}; thêm nút "đủ tiền" (đúng số phải trả) đứng đầu.
 */
final class CashSuggestions {

	static final int[] ROUND_VALUES = { 1000, 2000, 5000, 10000, 20000, 50000, 100000, 200000, 500000 };
	/** Alt+1..Alt+9. */
	static final int MAX = 9;

	private CashSuggestions() {
	}

	/** Các số tiền gợi ý, tăng dần, không trùng, tối đa {@value #MAX}; rỗng khi không phải trả gì. */
	static List<Double> forAmount(double totalDue) {
		double due = Math.round(totalDue);
		if (due <= 0) {
			return List.of();
		}
		TreeSet<Double> values = new TreeSet<>();
		values.add(due);
		for (int item : ROUND_VALUES) {
			double remainder = due % item;
			values.add(remainder == 0 ? due : due + (item - remainder));
		}
		List<Double> result = new ArrayList<>();
		for (Double value : values) {
			if (result.size() == MAX) {
				break;
			}
			result.add(value);
		}
		return result;
	}

	/** Nhãn ngắn trên nút: {@code 50k}, {@code 48,5k}, {@code 1,2tr}. */
	static String label(double amount) {
		if (amount >= 1_000_000) {
			return trim(amount / 1_000_000) + "tr";
		}
		return trim(amount / 1000) + "k";
	}

	private static String trim(double value) {
		double rounded = Math.round(value * 10) / 10.0;
		if (rounded == Math.rint(rounded)) {
			return String.valueOf((long) rounded);
		}
		return String.valueOf(rounded).replace('.', ',');
	}

	/** Nhân số đang gõ với 1.000 (nút "000"); {@code null} nếu không nhân được. */
	static Double times1000(Double value) {
		if (value == null || value <= 0 || value >= 1e9) {
			return null;
		}
		return value * 1000;
	}
}
