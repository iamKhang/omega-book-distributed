package com.omegabook.common.enums;

/**
 * Hạng thành viên của khách hàng, tính từ điểm tích lũy.
 * <p>
 * Thứ tự khai báo phải giữ nguyên: CSDL cũ lưu điều kiện của khuyến mãi hóa đơn
 * (Promotion.condition) theo ORDINAL của enum này.
 */
public enum CustomerRank {
	NOTHING("Không", 0),
	SILVER("Bạc", 1_000),
	GOLD("Vàng", 10_000),
	DIAMOND("Kim cương", 30_000);

	private final String displayName;
	private final int minScore;

	CustomerRank(String displayName, int minScore) {
		this.displayName = displayName;
		this.minScore = minScore;
	}

	public String displayName() {
		return displayName;
	}

	public int minScore() {
		return minScore;
	}

	/** Hạng tương ứng với điểm tích lũy (ngưỡng giống hệ thống cũ). */
	public static CustomerRank fromScore(int score) {
		CustomerRank result = NOTHING;
		for (CustomerRank rank : values()) {
			if (score >= rank.minScore) {
				result = rank;
			}
		}
		return result;
	}

	/** Khách hàng hạng này có đủ điều kiện cho khuyến mãi yêu cầu hạng {@code required} không. */
	public boolean satisfies(CustomerRank required) {
		return required == null || this.ordinal() >= required.ordinal();
	}
}
