package com.omegabook.server.report;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.omegabook.common.enums.ReportCompare;
import com.omegabook.common.enums.ReportGrouping;
import com.omegabook.server.common.ApiException;

class ReportPeriodTest {

	private static LocalDate d(String iso) {
		return LocalDate.parse(iso);
	}

	@Test
	void runningMonthComparesTheSameElapsedDays() {
		ReportPeriod period = ReportPeriod.of(d("2026-12-01"), d("2026-12-31"), d("2026-12-14"));
		assertThat(period.effectiveTo()).isEqualTo(d("2026-12-14"));

		ReportPeriod previous = period.compare(ReportCompare.PREVIOUS_PERIOD);
		assertThat(previous).isEqualTo(new ReportPeriod(d("2026-11-01"), d("2026-11-30"), d("2026-11-14")));

		ReportPeriod lastYear = period.compare(ReportCompare.PREVIOUS_YEAR);
		assertThat(lastYear).isEqualTo(new ReportPeriod(d("2025-12-01"), d("2025-12-31"), d("2025-12-14")));

		assertThat(period.compare(ReportCompare.NONE)).isNull();
		assertThat(period.compare(null)).isNull();
	}

	@Test
	void wholeMonthsShiftByMonthsToTheEndOfTheMonth() {
		ReportPeriod february = ReportPeriod.of(d("2026-02-01"), d("2026-02-28"), d("2026-12-14"));
		assertThat(february.compare(ReportCompare.PREVIOUS_PERIOD))
				.isEqualTo(new ReportPeriod(d("2026-01-01"), d("2026-01-31"), d("2026-01-31")));

		ReportPeriod quarter = ReportPeriod.of(d("2026-04-01"), d("2026-06-30"), d("2026-12-14"));
		assertThat(quarter.compare(ReportCompare.PREVIOUS_PERIOD))
				.isEqualTo(new ReportPeriod(d("2026-01-01"), d("2026-03-31"), d("2026-03-31")));

		// 30/3 lùi một tháng là 28/2 (không sang tháng 3).
		ReportPeriod march = ReportPeriod.of(d("2026-03-01"), d("2026-03-31"), d("2026-03-30"));
		assertThat(march.compare(ReportCompare.PREVIOUS_PERIOD))
				.isEqualTo(new ReportPeriod(d("2026-02-01"), d("2026-02-28"), d("2026-02-28")));
	}

	@Test
	void otherRangesShiftByTheirLength() {
		ReportPeriod week = ReportPeriod.of(d("2026-12-05"), d("2026-12-11"), d("2026-12-14"));
		assertThat(week.compare(ReportCompare.PREVIOUS_PERIOD))
				.isEqualTo(new ReportPeriod(d("2026-11-28"), d("2026-12-04"), d("2026-12-04")));

		// Kỳ chưa hết: kỳ so sánh cũng chỉ lấy số ngày đã qua (5 ngày).
		ReportPeriod running = ReportPeriod.of(d("2026-12-10"), d("2026-12-20"), d("2026-12-14"));
		assertThat(running.compare(ReportCompare.PREVIOUS_PERIOD))
				.isEqualTo(new ReportPeriod(d("2026-11-29"), d("2026-12-09"), d("2026-12-03")));
	}

	@Test
	void leapDayComparesWithTheLastDayOfFebruary() {
		ReportPeriod leapDay = ReportPeriod.of(d("2028-02-29"), d("2028-02-29"), d("2028-03-01"));
		assertThat(leapDay.compare(ReportCompare.PREVIOUS_YEAR))
				.isEqualTo(new ReportPeriod(d("2027-02-28"), d("2027-02-28"), d("2027-02-28")));
	}

	@Test
	void futurePeriodIsEmpty() {
		ReportPeriod future = ReportPeriod.of(d("2026-12-20"), d("2026-12-25"), d("2026-12-14"));
		assertThat(future.empty()).isTrue();
		assertThat(future.buckets(ReportGrouping.DAY)).isEmpty();
		assertThat(future.compare(ReportCompare.PREVIOUS_PERIOD).empty()).isTrue();
		assertThat(future.compare(ReportCompare.PREVIOUS_YEAR).empty()).isTrue();
	}

	@Test
	void rejectsReversedOrTooLongRanges() {
		assertThatThrownBy(() -> ReportPeriod.of(d("2026-12-02"), d("2026-12-01"), d("2026-12-14")))
				.isInstanceOf(ApiException.class);
		assertThatThrownBy(() -> ReportPeriod.of(d("2025-01-01"), d("2026-01-02"), d("2026-12-14")))
				.isInstanceOf(ApiException.class);
		assertThat(ReportPeriod.of(d("2024-01-01"), d("2024-12-31"), d("2026-12-14")).effectiveTo())
				.isEqualTo(d("2024-12-31"));
		assertThatThrownBy(() -> ReportPeriod.of(null, d("2026-12-01"), d("2026-12-14")))
				.isInstanceOf(ApiException.class);
	}

	@Test
	void bucketsStopAtTodayAndFollowWeeksAndMonths() {
		ReportPeriod december = ReportPeriod.of(d("2026-12-01"), d("2026-12-31"), d("2026-12-14"));
		assertThat(december.buckets(ReportGrouping.DAY)).hasSize(14);

		// 01/12/2026 là thứ Ba: tuần đầu tới Chủ nhật 06/12.
		List<ReportPeriod> weeks = december.buckets(ReportGrouping.WEEK);
		assertThat(weeks).extracting(ReportPeriod::from).containsExactly(d("2026-12-01"), d("2026-12-07"),
				d("2026-12-14"));
		assertThat(weeks).extracting(ReportPeriod::effectiveTo).containsExactly(d("2026-12-06"), d("2026-12-13"),
				d("2026-12-14"));

		ReportPeriod span = ReportPeriod.of(d("2026-11-15"), d("2027-01-10"), d("2027-02-01"));
		List<ReportPeriod> months = span.buckets(ReportGrouping.MONTH);
		assertThat(months).extracting(ReportPeriod::from).containsExactly(d("2026-11-15"), d("2026-12-01"),
				d("2027-01-01"));
		assertThat(months).extracting(ReportPeriod::effectiveTo).containsExactly(d("2026-11-30"), d("2026-12-31"),
				d("2027-01-10"));

		ReportPeriod.BucketIndex index = new ReportPeriod.BucketIndex(months);
		assertThat(index.indexOf(d("2026-11-15").atStartOfDay())).isZero();
		assertThat(index.indexOf(d("2026-12-31").atTime(23, 59))).isEqualTo(1);
		assertThat(index.indexOf(d("2027-01-10").atTime(12, 0))).isEqualTo(2);
		assertThat(index.indexOf(d("2027-01-11").atStartOfDay())).isEqualTo(-1);
		assertThat(index.indexOf(d("2026-11-14").atTime(23, 59))).isEqualTo(-1);
	}

	@Test
	void partialRangesEndingOnTheLastDayOfFebruaryKeepTheirLengthAYearBack() {
		// "Hôm qua" ngày 1/3/2029 so với đúng 28/2/2028, không phải 28–29/2/2028.
		ReportPeriod yesterday = ReportPeriod.of(d("2029-02-28"), d("2029-02-28"), d("2029-03-01"));
		assertThat(yesterday.compare(ReportCompare.PREVIOUS_YEAR))
				.isEqualTo(new ReportPeriod(d("2028-02-28"), d("2028-02-28"), d("2028-02-28")));

		ReportPeriod lastWeek = ReportPeriod.of(d("2029-02-22"), d("2029-02-28"), d("2029-03-01"));
		assertThat(lastWeek.compare(ReportCompare.PREVIOUS_YEAR))
				.isEqualTo(new ReportPeriod(d("2028-02-22"), d("2028-02-28"), d("2028-02-28")));

		// Trọn tháng vẫn so với trọn tháng.
		ReportPeriod february = ReportPeriod.of(d("2029-02-01"), d("2029-02-28"), d("2029-03-01"));
		assertThat(february.compare(ReportCompare.PREVIOUS_YEAR))
				.isEqualTo(new ReportPeriod(d("2028-02-01"), d("2028-02-29"), d("2028-02-29")));
	}

	private static List<ReportPeriod> compareBuckets(ReportPeriod period, ReportCompare mode, ReportGrouping grouping) {
		return period.compareBuckets(mode, period.compare(mode), period.buckets(grouping));
	}

	@Test
	void compareBucketsShiftEachBucketTheWayThePeriodWasShifted() {
		// "Tháng này" tới 14/12, theo tuần: 1–6/12, 7–13/12, 14/12 so với 1–6/11, 7–13/11, 14/11.
		ReportPeriod december = ReportPeriod.of(d("2026-12-01"), d("2026-12-31"), d("2026-12-14"));
		List<ReportPeriod> weeks = compareBuckets(december, ReportCompare.PREVIOUS_PERIOD, ReportGrouping.WEEK);
		assertThat(weeks).extracting(ReportPeriod::from).containsExactly(d("2026-11-01"), d("2026-11-07"),
				d("2026-11-14"));
		assertThat(weeks).extracting(ReportPeriod::effectiveTo).containsExactly(d("2026-11-06"), d("2026-11-13"),
				d("2026-11-14"));

		// Khoảng tự chọn 3–12/12 theo tuần: 4 ngày + 6 ngày, so với đúng 4 + 6 ngày liền trước.
		ReportPeriod custom = ReportPeriod.of(d("2026-12-03"), d("2026-12-12"), d("2026-12-14"));
		List<ReportPeriod> customWeeks = compareBuckets(custom, ReportCompare.PREVIOUS_PERIOD, ReportGrouping.WEEK);
		assertThat(customWeeks).extracting(ReportPeriod::from).containsExactly(d("2026-11-23"), d("2026-11-27"));
		assertThat(customWeeks).extracting(ReportPeriod::effectiveTo).containsExactly(d("2026-11-26"),
				d("2026-12-02"));

		// 15/1–14/3 theo tháng: 17, 28, 14 ngày so với 17, 28, 14 ngày (lùi 59 ngày).
		ReportPeriod span = ReportPeriod.of(d("2026-01-15"), d("2026-03-14"), d("2026-12-14"));
		List<ReportPeriod> months = compareBuckets(span, ReportCompare.PREVIOUS_PERIOD, ReportGrouping.MONTH);
		assertThat(months).extracting(ReportPeriod::from).containsExactly(d("2025-11-17"), d("2025-12-04"),
				d("2026-01-01"));
		assertThat(months).extracting(ReportPeriod::effectiveTo).containsExactly(d("2025-12-03"), d("2025-12-31"),
				d("2026-01-14"));

		// Cùng kỳ năm trước theo tuần: cùng ngày, cùng độ dài.
		List<ReportPeriod> lastYear = compareBuckets(december, ReportCompare.PREVIOUS_YEAR, ReportGrouping.WEEK);
		assertThat(lastYear).extracting(ReportPeriod::from).containsExactly(d("2025-12-01"), d("2025-12-07"),
				d("2025-12-14"));
		assertThat(lastYear).extracting(ReportPeriod::effectiveTo).containsExactly(d("2025-12-06"), d("2025-12-13"),
				d("2025-12-14"));

		// Quý theo tháng: từng tháng so với đúng tháng tương ứng.
		ReportPeriod quarter = ReportPeriod.of(d("2026-04-01"), d("2026-06-30"), d("2026-12-14"));
		List<ReportPeriod> quarterMonths = compareBuckets(quarter, ReportCompare.PREVIOUS_PERIOD,
				ReportGrouping.MONTH);
		assertThat(quarterMonths).extracting(ReportPeriod::from).containsExactly(d("2026-01-01"), d("2026-02-01"),
				d("2026-03-01"));
		assertThat(quarterMonths).extracting(ReportPeriod::effectiveTo).containsExactly(d("2026-01-31"),
				d("2026-02-28"), d("2026-03-31"));
	}

	@Test
	void daysWithoutACounterpartInAShorterMonthHaveNoCompareBucket() {
		ReportPeriod march = ReportPeriod.of(d("2026-03-01"), d("2026-03-31"), d("2026-12-14"));
		List<ReportPeriod> days = compareBuckets(march, ReportCompare.PREVIOUS_PERIOD, ReportGrouping.DAY);
		assertThat(days).hasSize(31);
		assertThat(days.get(27)).isEqualTo(new ReportPeriod(d("2026-02-28"), d("2026-02-28"), d("2026-02-28")));
		assertThat(days.subList(28, 31)).containsOnlyNulls();

		ReportPeriod.BucketIndex index = new ReportPeriod.BucketIndex(days);
		assertThat(index.indexOf(d("2026-02-28").atTime(10, 0))).isEqualTo(27);
		assertThat(index.indexOf(d("2026-03-01").atTime(10, 0))).isEqualTo(-1);

		// Kỳ đang chạy: các ngày sau hôm nay không có trong chuỗi chính nên chuỗi so sánh cũng dừng ở đó.
		ReportPeriod running = ReportPeriod.of(d("2026-12-01"), d("2026-12-31"), d("2026-12-14"));
		assertThat(compareBuckets(running, ReportCompare.PREVIOUS_PERIOD, ReportGrouping.DAY)).hasSize(14)
				.doesNotContainNull();
	}
}
