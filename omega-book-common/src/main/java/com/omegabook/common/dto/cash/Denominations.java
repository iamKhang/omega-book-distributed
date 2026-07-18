package com.omegabook.common.dto.cash;

import java.util.Collection;
import java.util.List;

/** Mệnh giá tiền Việt Nam đang lưu hành dùng khi đếm két, từ lớn tới nhỏ. */
public final class Denominations {

	public static final List<Integer> VALUES = List.of(500_000, 200_000, 100_000, 50_000, 20_000, 10_000, 5_000,
			2_000, 1_000, 500);

	private Denominations() {
	}

	public static boolean isValid(int denomination) {
		return VALUES.contains(denomination);
	}

	/** Tổng tiền của các dòng đếm. */
	public static double total(Collection<CashCountLine> lines) {
		return lines.stream().mapToDouble(line -> (double) line.denomination() * line.quantity()).sum();
	}
}
