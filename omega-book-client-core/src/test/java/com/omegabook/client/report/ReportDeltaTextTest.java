package com.omegabook.client.report;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.omegabook.common.dto.report.ReportHeader;
import com.omegabook.common.dto.report.SalesPoint;
import com.omegabook.common.enums.CustomerRank;
import com.omegabook.common.enums.ReportCompare;
import com.omegabook.common.enums.ReportGrouping;

/** So sánh kỳ ở ô số ({@link ReportDelta}) và chữ dùng chung của các màn hình thống kê ({@link ReportText}). */
class ReportDeltaTextTest {

	@Test
	void moneyAndCountChangesArePercentWithDirectionAndTone() {
		ReportDelta up = ReportDelta.money(125, 100.0, true);
		assertEquals("+25%", up.changeText());
		assertEquals(ReportDelta.Direction.UP, up.direction());
		assertTrue(up.better());
		assertEquals("Kỳ so sánh: " + ReportFormat.money(100), up.caption());

		ReportDelta returns = ReportDelta.money(125, 100.0, false);
		assertEquals(ReportDelta.Direction.UP, returns.direction());
		assertFalse(returns.better(), "Hàng trả tăng là xấu đi");

		ReportDelta down = ReportDelta.count(97, 100L, true);
		assertEquals("−3%", down.changeText());
		assertEquals(ReportDelta.Direction.DOWN, down.direction());
		assertFalse(down.better());

		ReportDelta decimals = ReportDelta.decimal(1.125, 1.0, 2, true);
		assertEquals("+12,5%", decimals.changeText());
		assertEquals(ReportFormat.decimal(1.0, 2), decimals.previousText());
	}

	@Test
	void roundsToOneDecimalBeforeDecidingDirection() {
		ReportDelta flat = ReportDelta.money(100.04, 100.0, true);
		assertEquals("0%", flat.changeText());
		assertEquals(ReportDelta.Direction.FLAT, flat.direction());
		assertNull(flat.better());
	}

	@Test
	void noPreviousPeriodOrZeroPrevious() {
		assertNull(ReportDelta.money(100, null, true), "Không so sánh");
		assertNull(ReportDelta.rate(10, null, true));
		ReportDelta fromZero = ReportDelta.money(100, 0.0, true);
		assertEquals("", fromZero.changeText(), "Kỳ trước bằng 0: không tính % thay đổi");
		assertNull(fromZero.direction());
		assertEquals(ReportFormat.money(0), fromZero.previousText());
	}

	@Test
	void ratesCompareInPercentagePoints() {
		ReportDelta delta = ReportDelta.rate(48, 45.0, true);
		assertEquals("+3 điểm %", delta.changeText());
		assertEquals(ReportFormat.percent(45.0), delta.previousText());
		assertEquals("−2,5 điểm %", ReportDelta.rate(40, 42.5, true).changeText());
		assertEquals("0 điểm %", ReportDelta.rate(40.01, 40.0, true).changeText());
		assertEquals(ReportDelta.Direction.FLAT, ReportDelta.rate(40.01, 40.0, true).direction());
	}

	@Test
	void periodProblems() {
		LocalDate day = LocalDate.of(2026, 12, 1);
		assertNull(ReportText.periodProblem(day, day));
		assertEquals("Chọn ngày bắt đầu và ngày kết thúc của kỳ", ReportText.periodProblem(null, day));
		assertEquals("Ngày bắt đầu phải trước hoặc bằng ngày kết thúc", ReportText.periodProblem(day, day.minusDays(1)));
		assertEquals("Kỳ thống kê dài tối đa 366 ngày", ReportText.periodProblem(day, day.plusDays(366)));
		assertNull(ReportText.periodProblem(day, day.plusDays(365)));
	}

	@Test
	void describesScopeOfReturnedFigures() {
		ReportHeader header = new ReportHeader(null, "Toàn chuỗi", true, LocalDate.of(2026, 12, 1),
				LocalDate.of(2026, 12, 31), LocalDate.of(2026, 12, 14), LocalDate.of(2026, 11, 1),
				LocalDate.of(2026, 11, 14), true);
		assertEquals(List.of("Cửa hàng: Toàn chuỗi", "Kỳ: 01/12/2026 – 31/12/2026 (số liệu tới 14/12/2026)",
				"So sánh: " + ReportCompare.PREVIOUS_PERIOD.displayName() + " (01/11/2026 – 14/11/2026)"),
				ReportText.describeLines(header, ReportCompare.PREVIOUS_PERIOD));
		assertEquals(2, ReportText.describeLines(header, null).size(), "Báo cáo không có so sánh");
		assertEquals("So sánh: " + ReportCompare.NONE.displayName(),
				ReportText.describeLines(header, ReportCompare.NONE).get(2));
	}

	@Test
	void labelsForAxisTablesRatesAndRanks() {
		SalesPoint week = new SalesPoint(LocalDate.of(2026, 12, 7), LocalDate.of(2026, 12, 13), null);
		SalesPoint month = new SalesPoint(LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 14), null);
		assertEquals("07/12", ReportText.chartLabel(ReportGrouping.WEEK, week, true));
		assertEquals("07/12/26", ReportText.chartLabel(ReportGrouping.DAY, week, false));
		assertEquals("12/2026", ReportText.chartLabel(ReportGrouping.MONTH, month, true));
		assertEquals("07/12/2026", ReportText.tableLabel(ReportGrouping.DAY, week));
		assertEquals("Tháng 12/2026 (01/12/2026 – 14/12/2026)", ReportText.tableLabel(ReportGrouping.MONTH, month));
		assertEquals("Tháng 11/2026", ReportText.tableLabel(ReportGrouping.MONTH,
				new SalesPoint(LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 30), null)));
		assertTrue(ReportText.sameYear(List.of(week, month)));
		assertFalse(ReportText.sameYear(List.of(new SalesPoint(LocalDate.of(2025, 12, 29), LocalDate.of(2026, 1, 4),
				null))));

		assertEquals("Không chịu thuế", ReportText.salesVatRate(0.0));
		assertEquals("0% / không chịu thuế", ReportText.voucherVatRate(0.0));
		assertEquals("Không rõ thuế suất", ReportText.salesVatRate(null));
		assertEquals("8%", ReportText.salesVatRate(8.0).replace(",0", ""));
		assertEquals("Chưa có hạng", ReportText.rankName(CustomerRank.NOTHING));
		assertEquals("Vàng", ReportText.rankName(CustomerRank.GOLD));
		assertEquals("Không rõ", ReportText.rankName(null));
	}
}
