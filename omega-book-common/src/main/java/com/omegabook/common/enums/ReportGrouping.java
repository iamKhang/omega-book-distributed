package com.omegabook.common.enums;

/** Nhóm số liệu theo thời gian trên biểu đồ, bảng doanh thu. */
public enum ReportGrouping {
	DAY("Ngày"),
	/** Tuần bắt đầu từ thứ Hai. */
	WEEK("Tuần"),
	MONTH("Tháng");

	private final String displayName;

	ReportGrouping(String displayName) {
		this.displayName = displayName;
	}

	public String displayName() {
		return displayName;
	}
}
