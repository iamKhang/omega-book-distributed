package com.omegabook.client.report;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDate;

import org.junit.jupiter.api.Test;

import com.omegabook.common.enums.ReportGrouping;

class ReportHelpersTest {

	private static final LocalDate TODAY = LocalDate.of(2024, 2, 14);

	@Test
	void presetsCoverWholeCalendarPeriods() {
		assertEquals(new ReportPeriod.Range(TODAY, TODAY), ReportPeriod.TODAY.range(TODAY));
		assertEquals(new ReportPeriod.Range(LocalDate.of(2024, 2, 8), TODAY), ReportPeriod.LAST_7_DAYS.range(TODAY));
		assertEquals(new ReportPeriod.Range(LocalDate.of(2024, 2, 1), LocalDate.of(2024, 2, 29)),
				ReportPeriod.THIS_MONTH.range(TODAY));
		assertEquals(new ReportPeriod.Range(LocalDate.of(2024, 1, 1), LocalDate.of(2024, 1, 31)),
				ReportPeriod.LAST_MONTH.range(TODAY));
		assertEquals(366, ReportPeriod.THIS_YEAR.range(TODAY).days());
		assertNull(ReportPeriod.CUSTOM.range(TODAY));

		assertEquals(ReportGrouping.DAY, ReportPeriod.THIS_MONTH.range(TODAY).suggestedGrouping());
		assertEquals(ReportGrouping.WEEK,
				new ReportPeriod.Range(LocalDate.of(2024, 1, 1), LocalDate.of(2024, 3, 31)).suggestedGrouping());
		assertEquals(ReportGrouping.MONTH, ReportPeriod.THIS_YEAR.range(TODAY).suggestedGrouping());
	}

	@Test
	void formatsChangesSharesAndCompactMoney() {
		assertNull(ReportFormat.change(100, 0), "Kỳ trước bằng 0 thì không tính % thay đổi");
		assertEquals(-50.0, ReportFormat.change(-150, -100));
		assertEquals(25.0, ReportFormat.share(1, 4));
		assertNull(ReportFormat.share(1, 0));
		assertEquals("▲ 12,5%", ReportFormat.changeText(12.46));
		assertEquals("▼ 3%", ReportFormat.changeText(-3.0));
		assertEquals("0%", ReportFormat.changeText(0.04));
		assertEquals("1,25 tỷ", ReportFormat.compactMoney(1_250_000_000));
		assertEquals("−350 tr", ReportFormat.compactMoney(-350_000_000));
		assertEquals("", ReportFormat.money((Double) null), "Không có quyền thì để trống, không ghi 0");
		assertFalse(ReportFormat.nonZero(0.3));
		assertTrue(ReportFormat.nonZero(-0.6));
	}

	@Test
	void formatsRanges() {
		assertEquals("14/02/2024", ReportFormat.range(TODAY, TODAY));
		assertEquals("01/02/2024 – 14/02/2024", ReportFormat.range(LocalDate.of(2024, 2, 1), TODAY));
		assertEquals("", ReportFormat.range(null, TODAY));
	}
}
