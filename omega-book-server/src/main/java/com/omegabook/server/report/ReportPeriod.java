package com.omegabook.server.report;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.List;
import java.util.NavigableMap;
import java.util.TreeMap;

import com.omegabook.common.enums.ReportCompare;
import com.omegabook.common.enums.ReportGrouping;
import com.omegabook.server.common.FieldErrors;

/**
 * Kỳ báo cáo (hàm thuần). Số liệu chỉ tới {@link #effectiveTo()}: ngày cuối kỳ hoặc hôm nay nếu kỳ chưa hết. Lọc theo
 * khoảng nửa mở [{@link #start()}, {@link #end()}).
 *
 * @param from        ngày đầu kỳ
 * @param to          ngày cuối kỳ người dùng chọn
 * @param effectiveTo ngày cuối có số liệu; trước {@code from} khi kỳ chưa bắt đầu (kỳ rỗng)
 */
record ReportPeriod(LocalDate from, LocalDate to, LocalDate effectiveTo) {

	/** Kỳ dài nhất xem được một lần. */
	static final int MAX_DAYS = 366;

	static ReportPeriod of(LocalDate from, LocalDate to, LocalDate today) {
		if (from == null) {
			throw FieldErrors.invalid("from", "Chưa chọn ngày bắt đầu");
		}
		if (to == null) {
			throw FieldErrors.invalid("to", "Chưa chọn ngày kết thúc");
		}
		if (from.isAfter(to)) {
			throw FieldErrors.invalid("from", "Ngày bắt đầu phải trước hoặc bằng ngày kết thúc");
		}
		if (ChronoUnit.DAYS.between(from, to) + 1 > MAX_DAYS) {
			throw FieldErrors.invalid("to", "Chỉ xem được tối đa " + MAX_DAYS + " ngày một lần");
		}
		LocalDate effective = to.isAfter(today) ? today : to;
		return new ReportPeriod(from, to, effective.isBefore(from) ? from.minusDays(1) : effective);
	}

	boolean empty() {
		return effectiveTo.isBefore(from);
	}

	LocalDateTime start() {
		return from.atStartOfDay();
	}

	LocalDateTime end() {
		return effectiveTo.plusDays(1).atStartOfDay();
	}

	boolean contains(LocalDateTime at) {
		return at != null && !at.isBefore(start()) && at.isBefore(end());
	}

	/**
	 * Kỳ so sánh, cùng số ngày có số liệu. Kỳ trọn tháng (từ ngày 1 tới ngày cuối tháng) lùi đúng số tháng, để "tháng
	 * này" so với "tháng trước" (1–14/12 với 1–14/11); cùng kỳ năm trước lùi 12 tháng; kỳ khác lùi đúng độ dài kỳ.
	 *
	 * @return {@code null} khi không so sánh
	 */
	ReportPeriod compare(ReportCompare mode) {
		if (mode == null || mode == ReportCompare.NONE) {
			return null;
		}
		Shift shift = shift(mode);
		LocalDate compareFrom = shift.start(from);
		LocalDate compareTo = shift.end(from, to);
		LocalDate compareEffective;
		if (empty()) {
			compareEffective = compareFrom.minusDays(1);
		} else if (effectiveTo.equals(to)) {
			compareEffective = compareTo;
		} else {
			LocalDate shifted = shift.start(effectiveTo);
			compareEffective = shifted.isAfter(compareTo) ? compareTo : shifted;
		}
		return new ReportPeriod(compareFrom, compareTo, compareEffective);
	}

	/**
	 * Các nhóm của kỳ so sánh {@code compare} ứng với {@code buckets} của kỳ này: mỗi nhóm lùi đúng như cách lùi cả kỳ,
	 * nên nhóm thứ i của hai bên cùng vị trí và cùng độ dài (trừ khi tháng ngắn hơn). Phần tử {@code null} khi nhóm đó
	 * không có ngày tương ứng ở kỳ so sánh (ví dụ ngày 29–31/3 khi so với tháng 2, hoặc phần sau ngày có số liệu).
	 */
	List<ReportPeriod> compareBuckets(ReportCompare mode, ReportPeriod compare, List<ReportPeriod> buckets) {
		Shift shift = shift(mode);
		List<ReportPeriod> result = new ArrayList<>(buckets.size());
		LocalDate nextFree = compare.from();
		for (ReportPeriod bucket : buckets) {
			LocalDate start = shift.start(bucket.from());
			if (start.isBefore(nextFree)) {
				start = nextFree; // tháng ngắn hơn: 29, 30, 31/3 đều rơi vào 28/2
			}
			LocalDate end = shift.end(bucket.from(), bucket.effectiveTo());
			if (end.isAfter(compare.effectiveTo())) {
				end = compare.effectiveTo();
			}
			if (end.isBefore(start)) {
				result.add(null);
			} else {
				result.add(new ReportPeriod(start, end, end));
				nextFree = end.plusDays(1);
			}
		}
		return result;
	}

	private Shift shift(ReportCompare mode) {
		if (mode == ReportCompare.PREVIOUS_YEAR) {
			return new Shift(0, 12);
		}
		if (wholeMonths(from, to)) {
			return new Shift(0, ChronoUnit.MONTHS.between(YearMonth.from(from), YearMonth.from(to)) + 1);
		}
		return new Shift(ChronoUnit.DAYS.between(from, to) + 1, 0);
	}

	private static boolean wholeMonths(LocalDate from, LocalDate to) {
		return from.getDayOfMonth() == 1 && to.equals(YearMonth.from(to).atEndOfMonth());
	}

	/** Cách lùi một kỳ: theo số ngày, hoặc theo số tháng (cuối tháng về cuối tháng chỉ khi trọn tháng). */
	private record Shift(long days, long months) {

		LocalDate start(LocalDate date) {
			return months > 0 ? date.minusMonths(months) : date.minusDays(days);
		}

		LocalDate end(LocalDate from, LocalDate to) {
			if (months == 0) {
				return to.minusDays(days);
			}
			return wholeMonths(from, to) ? YearMonth.from(to).minusMonths(months).atEndOfMonth() : to.minusMonths(months);
		}
	}

	/** Các ngày, tuần (từ thứ Hai) hoặc tháng của kỳ, cắt theo kỳ, chỉ tới {@link #effectiveTo()}. */
	List<ReportPeriod> buckets(ReportGrouping grouping) {
		List<ReportPeriod> result = new ArrayList<>();
		LocalDate start = from;
		while (!start.isAfter(effectiveTo)) {
			LocalDate end = switch (grouping == null ? ReportGrouping.DAY : grouping) {
			case DAY -> start;
			case WEEK -> start.with(TemporalAdjusters.nextOrSame(DayOfWeek.SUNDAY));
			case MONTH -> YearMonth.from(start).atEndOfMonth();
			};
			if (end.isAfter(effectiveTo)) {
				end = effectiveTo;
			}
			result.add(new ReportPeriod(start, end, end));
			start = end.plusDays(1);
		}
		return result;
	}

	/** Tra nhanh một thời điểm thuộc nhóm nào trong danh sách nhóm (bỏ qua phần tử {@code null}, khoảng trống). */
	static final class BucketIndex {
		private final NavigableMap<LocalDate, Integer> starts = new TreeMap<>();
		private final List<ReportPeriod> buckets;

		BucketIndex(List<ReportPeriod> buckets) {
			this.buckets = buckets;
			for (int i = 0; i < buckets.size(); i++) {
				if (buckets.get(i) != null) {
					starts.put(buckets.get(i).from(), i);
				}
			}
		}

		/** Vị trí nhóm, {@code -1} khi ngoài mọi nhóm. */
		int indexOf(LocalDateTime at) {
			if (at == null) {
				return -1;
			}
			LocalDate date = at.toLocalDate();
			var entry = starts.floorEntry(date);
			return entry == null || date.isAfter(buckets.get(entry.getValue()).effectiveTo()) ? -1 : entry.getValue();
		}
	}
}
