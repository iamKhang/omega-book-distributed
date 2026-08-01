package com.omegabook.common.enums;

/** Kỳ so sánh của một báo cáo. */
public enum ReportCompare {
	NONE("Không so sánh"),
	/** Kỳ ngay trước, cùng độ dài; kỳ trọn tháng thì lùi đúng số tháng (1–14/12 so với 1–14/11). */
	PREVIOUS_PERIOD("Kỳ trước"),
	/** Cùng ngày năm trước. */
	PREVIOUS_YEAR("Cùng kỳ năm trước");

	private final String displayName;

	ReportCompare(String displayName) {
		this.displayName = displayName;
	}

	public String displayName() {
		return displayName;
	}
}
