package com.omegabook.client.report;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDate;
import java.util.List;

import javax.swing.SortOrder;

import org.junit.jupiter.api.Test;

import com.omegabook.client.export.ReportExcel;
import com.omegabook.client.report.ReportTable.Column;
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

	private record Line(String name, int quantity, Double profit) {
	}

	@Test
	void excelHasOnlyVisibleColumnsInViewOrderWithTotalLast() {
		ReportTable<Line> sortable = new ReportTable<Line>(true, Column.<Line>text("Tên", Line::name, 100),
				Column.<Line>integer("Số lượng", Line::quantity),
				Column.<Line>money("Lợi nhuận", Line::profit).profitOnly().whenEmpty("Chưa có"))
				.defaultSort("Số lượng", SortOrder.DESCENDING);
		List<Line> lines = List.of(new Line("A", 1, 10.0), new Line("B", 5, null));

		sortable.show(lines, null, false);
		ReportExcel.Table hidden = sortable.toExcel(null);
		assertEquals(List.of("Tên", "Số lượng"), hidden.columns().stream().map(ReportExcel.Column::name).toList());
		assertEquals(List.of(List.of("B", 5), List.of("A", 1)), hidden.rows());

		sortable.show(lines, null, true);
		ReportExcel.Table shown = sortable.toExcel("Bảng");
		assertEquals(3, shown.columns().size());
		assertEquals(List.of("B", 5, "Chưa có"), shown.rows().get(0), "Sắp xếp vẫn giữ sau khi hiện thêm cột");
		assertEquals(ReportExcel.Format.MONEY, shown.columns().get(2).format());

		ReportTable<Line> withTotal = new ReportTable<Line>(false, Column.<Line>text("Tên", Line::name, 100),
				Column.<Line>integer("Số lượng", Line::quantity));
		withTotal.show(lines, new Line("Tổng", 6, null), false);
		ReportExcel.Table total = withTotal.toExcel(null);
		assertTrue(total.lastRowIsTotal());
		assertEquals(List.of("Tổng", 6), total.rows().get(2));
	}
}
