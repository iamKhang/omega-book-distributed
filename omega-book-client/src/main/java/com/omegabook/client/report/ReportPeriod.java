package com.omegabook.client.report;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.time.temporal.TemporalAdjusters;

import com.omegabook.common.enums.ReportGrouping;

/**
 * Các kỳ chọn nhanh của màn hình thống kê. Kỳ đang chạy (tháng này, năm này) gửi trọn kỳ lên server; server chỉ lấy
 * số liệu tới hôm nay và lấy kỳ so sánh cùng số ngày đã qua.
 */
public enum ReportPeriod {
	TODAY("Hôm nay"),
	YESTERDAY("Hôm qua"),
	LAST_7_DAYS("7 ngày qua"),
	THIS_MONTH("Tháng này"),
	LAST_MONTH("Tháng trước"),
	THIS_YEAR("Năm nay"),
	/** Hai ô chọn ngày. */
	CUSTOM("Tùy chọn");

	/** Server từ chối kỳ dài hơn số ngày này. */
	public static final int MAX_DAYS = 366;

	private final String displayName;

	ReportPeriod(String displayName) {
		this.displayName = displayName;
	}

	public String displayName() {
		return displayName;
	}

	/** Khoảng ngày của kỳ tính từ {@code today}; {@code null} với {@link #CUSTOM}. */
	public Range range(LocalDate today) {
		return switch (this) {
		case TODAY -> new Range(today, today);
		case YESTERDAY -> new Range(today.minusDays(1), today.minusDays(1));
		case LAST_7_DAYS -> new Range(today.minusDays(6), today);
		case THIS_MONTH -> new Range(today.withDayOfMonth(1), today.with(TemporalAdjusters.lastDayOfMonth()));
		case LAST_MONTH -> {
			LocalDate start = today.withDayOfMonth(1).minusMonths(1);
			yield new Range(start, start.with(TemporalAdjusters.lastDayOfMonth()));
		}
		case THIS_YEAR -> new Range(today.withDayOfYear(1), today.with(TemporalAdjusters.lastDayOfYear()));
		case CUSTOM -> null;
		};
	}

	/** Khoảng ngày [from, to], tính cả hai đầu. */
	public record Range(LocalDate from, LocalDate to) {

		public long days() {
			return ChronoUnit.DAYS.between(from, to) + 1;
		}

		/** Cách nhóm hợp với độ dài kỳ: tới 1 tháng theo ngày, tới 3 tháng theo tuần, dài hơn theo tháng. */
		public ReportGrouping suggestedGrouping() {
			long days = days();
			return days <= 31 ? ReportGrouping.DAY : days <= 92 ? ReportGrouping.WEEK : ReportGrouping.MONTH;
		}
	}
}
