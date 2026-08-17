package com.omegabook.client.report;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import javax.swing.SortOrder;

import org.junit.jupiter.api.Test;

import com.omegabook.client.export.ReportExcel;
import com.omegabook.client.report.ReportTable.Column;

/** Phần giao diện Swing của thống kê (bảng). Phần tính toán: {@code ReportHelpersTest} ở client-core. */
class ReportTableTest {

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
