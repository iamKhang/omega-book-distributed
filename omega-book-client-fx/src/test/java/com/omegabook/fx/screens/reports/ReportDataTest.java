package com.omegabook.fx.screens.reports;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.omegabook.client.export.ReportExcel;
import com.omegabook.client.report.ProductGroups;
import com.omegabook.client.report.ReportDelta;
import com.omegabook.client.report.ReportFormat;
import com.omegabook.common.dto.report.CustomerReportDto;
import com.omegabook.common.dto.report.SalesPoint;
import com.omegabook.common.dto.report.SalesReportDto;
import com.omegabook.common.enums.ReportCompare;
import com.omegabook.fx.screens.reports.CampaignData.BillGroup;
import com.omegabook.fx.screens.reports.CustomerData.GroupLine;
import com.omegabook.fx.screens.reports.CustomerData.Lines;
import com.omegabook.fx.screens.reports.CustomerData.RankLine;
import com.omegabook.fx.screens.reports.SalesData.Line;
import com.omegabook.fx.screens.reports.SalesData.Tile;

/** Chuyển số liệu báo cáo thành ô số, dòng bảng, điểm biểu đồ (không cần JavaFX). */
class ReportDataTest {

	private static final LocalDate DAY = LocalDate.of(2026, 12, 1);

	@Test
	void salesTilesCompareWithPreviousPeriodAndProfitOnlyWhenVisible() {
		SalesReportDto data = ReportFixtures.sales(DAY, true, true, 1, 100_000, 300_000);
		Tile revenue = SalesData.revenue(data.totals(), data.compareTotals());
		assertEquals(ReportFormat.money(400_000), revenue.value());
		assertEquals("+100%", revenue.delta().changeText());
		assertEquals(ReportDelta.Direction.UP, revenue.delta().direction());
		assertTrue(revenue.delta().better());
		Tile returns = SalesData.returns(data.totals(), data.compareTotals());
		assertEquals("0%", returns.delta().changeText(), "Hàng trả bằng nhau");
		assertNull(SalesData.revenue(data.totals(), null).delta(), "Không so sánh: không có viên thay đổi");
		Tile profit = SalesData.profit(data.totals(), data.compareTotals());
		assertEquals(ReportFormat.money(120_000), profit.value());
		assertEquals("Tỉ suất " + ReportFormat.percent(30.0), profit.detail());

		SalesReportDto hidden = ReportFixtures.sales(DAY, false, true, 1, 100_000);
		assertNull(SalesData.profit(hidden.totals(), hidden.compareTotals()));
		assertNull(SalesData.uncostedWarning(hidden.totals(), false));
	}

	@Test
	void salesChartHasCompareSeriesAlignedByPosition() {
		SalesReportDto data = ReportFixtures.sales(DAY, false, true, 1, 100_000, 300_000, 0);
		List<ReportChart.Series> series = SalesData.chartSeries(data, ReportCompare.PREVIOUS_PERIOD);
		assertEquals(2, series.size());
		assertEquals("Kỳ này", series.get(0).name());
		assertEquals(ReportCompare.PREVIOUS_PERIOD.displayName(), series.get(1).name());
		assertEquals(List.of("01/12", "02/12", "03/12"),
				series.get(0).points().stream().map(ChartPoint::category).toList());
		assertEquals(series.get(0).points().stream().map(ChartPoint::category).toList(),
				series.get(1).points().stream().map(ChartPoint::category).toList(), "Cùng nhóm trên trục");
		assertEquals(150_000, series.get(1).points().get(1).value());
		assertEquals(1, series.get(0).points().get(1).index(), "Bấm cột: chỉ số trong chuỗi kỳ này");
		assertTrue(series.get(0).points().get(0).tooltip().contains("bấm để xem chứng từ"));

		assertEquals(1, SalesData.chartSeries(ReportFixtures.sales(DAY, false, false, 1, 100), ReportCompare.NONE)
				.size());
	}

	@Test
	void salesCompareSeriesShorterThanCurrentDrawsZero() {
		SalesReportDto full = ReportFixtures.sales(DAY, false, true, 1, 100, 200, 300);
		SalesReportDto shorter = new SalesReportDto(full.header(), full.grouping(), full.totals(),
				full.compareTotals(), full.series(), full.compareSeries().subList(0, 2), full.byStore(),
				full.byVatRate(), full.payments());
		List<ReportChart.Series> series = SalesData.chartSeries(shorter, ReportCompare.PREVIOUS_PERIOD);
		assertEquals(0, series.get(1).points().get(2).value());
		assertEquals("Không có ngày tương ứng", series.get(1).points().get(2).tooltip());
		List<Line> lines = SalesData.periodLines(shorter);
		assertNull(lines.get(2).compare());
		assertNull(lines.get(2).revenueChange());
		assertEquals(100.0, lines.get(0).revenueChange());
	}

	@Test
	void salesTablesStoresVatAndPayments() {
		SalesReportDto one = ReportFixtures.sales(DAY, false, false, 1, 100);
		assertTrue(SalesData.storeLines(one).isEmpty(), "Một cửa hàng: không có bảng theo cửa hàng");
		SalesReportDto two = ReportFixtures.sales(DAY, false, false, 2, 100);
		assertEquals(List.of("Omega Quận 1", "Omega Thủ Đức"),
				SalesData.storeLines(two).stream().map(Line::label).toList());
		assertEquals(List.of("Không chịu thuế", com.omegabook.client.report.ReportText.salesVatRate(8.0)),
				SalesData.vatLines(one).stream().map(SalesData.VatLine::label).toList());
		assertEquals(9, SalesData.paymentLines(one).size());
		assertEquals("Hoá đơn chuyển khoản PayOS", SalesData.paymentLines(one).get(2).label());
		assertNull(SalesData.paymentLines(one).get(4).count());
		assertEquals(1, SalesData.paymentLines(one).get(8).count());
		List<ReportChart.Series> pie = SalesData.paymentSeries(one);
		assertEquals(List.of("Tiền mặt", "ATM"), pie.get(0).points().stream().map(ChartPoint::category).toList());
		assertTrue(pie.get(0).points().get(0).tooltip().contains(ReportFormat.percent(60.0)));
		Line total = SalesData.totalLine(ReportFixtures.sales(DAY, false, true, 1, 100));
		assertEquals("Tổng", total.label());
		assertEquals(ReportFormat.range(DAY.minusDays(1), DAY.minusDays(1)), total.compareLabel());
	}

	@Test
	void chartPointsUniqueCategoriesAndTop() {
		List<ChartPoint> points = ChartPoint.uniqueCategories(List.of(new ChartPoint("A", 1, ""),
				new ChartPoint("A", 2, ""), new ChartPoint(" ", 3, ""), new ChartPoint("A (2)", 4, ""),
				new ChartPoint(null, 5, "")));
		assertEquals(List.of("A", "A (2)", "Không rõ", "A (2) (2)", "Không rõ (2)"),
				points.stream().map(ChartPoint::category).toList());
		assertEquals(2, ChartPoint.top(points, 2).size());
		assertEquals(5, ChartPoint.top(points, 10).size());
	}

	@Test
	void columnsFormatAndExportLikeScreen() {
		record Row(String name, Integer count, Double money, LocalDateTime at) {
		}
		ReportColumn<Row> name = ReportColumn.text("Tên", Row::name, 100);
		ReportColumn<Row> count = ReportColumn.<Row>integer("SL", Row::count).whenEmpty("Chưa có");
		ReportColumn<Row> money = ReportColumn.<Row>money("Tiền", Row::money).profitOnly();
		ReportColumn<Row> at = ReportColumn.dateTime("Lúc", Row::at);
		assertEquals(ReportFormat.money(1500), money.display(money.read(new Row("a", 1, 1500.0, null))));
		assertEquals("Chưa có", count.display(count.read(new Row("a", null, null, null))));
		assertEquals("01/12/2026 09:30", at.display(at.read(new Row("a", 1, 1.0, DAY.atTime(9, 30)))));
		assertFalse(money.visible(false, true));
		assertTrue(money.visible(true, false));
		assertTrue(ReportColumn.VALUE_ORDER.compare(2, 10) < 0, "Số sắp theo số");
		assertTrue(ReportColumn.VALUE_ORDER.compare(null, 1) < 0);
		assertTrue(ReportColumn.VALUE_ORDER.compare("b", "A") > 0, "Chữ không phân biệt hoa thường");

		Row total = new Row("Tổng", 3, 3.0, null);
		ReportExcel.Table table = ReportColumn.excel("Bảng", List.of(name, count), List.of(new Row("a", null, 1.0,
				null)), total);
		assertEquals(List.of("Tên", "SL"), table.columns().stream().map(ReportExcel.Column::name).toList());
		assertEquals(List.of("a", "Chưa có"), table.rows().get(0));
		assertEquals(List.of("Tổng", 3), table.rows().get(1));
		assertTrue(table.lastRowIsTotal());
	}

	@Test
	void campaignGroupsPieAndTopDiscounts() {
		List<BillGroup> groups = CampaignData.promotionGroups(ReportFixtures.promotions(DAY, DAY));
		assertEquals(List.of("Có khuyến mãi", "Không có khuyến mãi", "Tổng"),
				groups.stream().map(BillGroup::label).toList());
		assertEquals(30.0, groups.get(0).billShare());
		assertEquals(100.0, groups.get(2).billShare());
		assertEquals(30_000, groups.get(0).average());
		assertNull(CampaignData.billGroups("a", 0, 0, "b", 0, 0).get(2).billShare(), "Không có hoá đơn");
		assertNull(CampaignData.billGroups("a", 0, 0, "b", 0, 0).get(0).average());
		assertEquals(2, CampaignData.billPie(groups).get(0).points().size());

		List<ChartPoint> top = CampaignData.promotionChart(ReportFixtures.promotions(DAY, DAY)).get(0).points();
		assertEquals(CampaignData.CHART_LIMIT, top.size());
		assertEquals("Chương trình 12", top.get(0).category(), "Giảm nhiều nhất trước");
		assertTrue(CampaignData.limitNote(12, "chương trình").contains("10 chương trình"));
		assertEquals("", CampaignData.limitNote(10, "chương trình"));

		List<CampaignData.VatRow> vat = CampaignData.vatRows(ReportFixtures.vouchers(DAY, DAY));
		assertEquals("0% / không chịu thuế", vat.get(0).label());
		assertEquals(List.of("Tết", "Sinh nhật"), CampaignData.voucherChart(ReportFixtures.vouchers(DAY, DAY)).get(0)
				.points().stream().map(ChartPoint::category).toList());
	}

	@Test
	void customerTilesRanksAndDemographics() {
		CustomerReportDto data = ReportFixtures.customers(DAY, DAY, true);
		Tile share = CustomerData.memberShare(data.totals(), data.compareTotals());
		assertEquals(ReportFormat.percent(48.0), share.value());
		assertEquals("+3 điểm %", share.delta().changeText(), "Tỉ lệ so bằng điểm %");
		assertEquals("+5 điểm %", CustomerData.repeat(data.totals(), data.compareTotals()).delta().changeText());
		assertEquals("+33,3%", CustomerData.customers(data.totals(), data.compareTotals()).delta().changeText());

		Lines<RankLine> ranks = CustomerData.rankLines(data.byRank());
		assertEquals(List.of("Chưa có hạng", "Bạc", "Vàng"), ranks.rows().stream().map(RankLine::label).toList(),
				"Theo thứ tự hạng, không theo thứ tự server");
		assertEquals(4_300_000, ranks.total().revenue());
		assertEquals(100.0, ranks.total().share());
		assertNull(CustomerData.rankLines(List.of()).total());

		Lines<GroupLine> groups = CustomerData.groupLines(data.byDemographic());
		assertEquals(3 * 4, groups.rows().size(), "Nam, Nữ, Không rõ × 3 nhóm tuổi và Không rõ");
		assertEquals("Nam · Không rõ", groups.rows().get(3).label());
		assertEquals(5, groups.rows().get(3).customers());
		assertEquals(40, groups.total().customers());
		List<ReportChart.Series> byCount = CustomerData.demographicSeries(groups.rows(), data.byDemographic(), false);
		assertEquals(List.of("Nam", "Nữ", "Không rõ"), byCount.stream().map(ReportChart.Series::name).toList());
		assertEquals(20, byCount.get(1).points().get(1).value());
		assertEquals(2_500_000,
				CustomerData.demographicSeries(groups.rows(), data.byDemographic(), true).get(1).points().get(1)
						.value());
		assertTrue(CustomerData.demographicSeries(List.of(), List.of(), true).isEmpty());
		assertEquals(2, CustomerData.groupLines(List.of()).rows().size() / 4, "Không có khách: chỉ Nam, Nữ");
	}

	@Test
	void employeeChartByNameAndTotals() {
		var data = ReportFixtures.employees(DAY, DAY, true, false);
		List<ReportChart.Series> chart = EmployeeReportView.chartSeries(data.sellers(), false);
		assertEquals(List.of("Nguyễn Văn An", "Trần Bình"),
				chart.get(0).points().stream().map(ChartPoint::category).toList(), "Theo tên, không xếp hạng");
		assertEquals("Nguyễn Văn An · Omega Quận 1",
				EmployeeReportView.chartSeries(data.sellers(), true).get(0).points().get(0).category());
		assertEquals("2 dòng  ·  Số hoá đơn: 100  ·  Doanh thu thuần: " + ReportFormat.money(9_000_000)
				+ "  ·  Lợi nhuận gộp: " + ReportFormat.money(2_500_000),
				EmployeeReportView.sellerTotals(data.sellers(), true));
	}

	@Test
	void productGroupChartKeepsTopGroups() {
		List<ProductGroups.GroupRow> groups = new ArrayList<>();
		for (int i = 0; i < 20; i++) {
			groups.add(new ProductGroups.GroupRow("Nhóm " + i, 1, 1, 0, 1, 100 - i, null, null, null, null));
		}
		List<ReportChart.Series> series = ProductReportView.groupSeries(groups, ProductGroups.Measure.NET_REVENUE);
		assertEquals(ProductReportView.GROUP_CHART_LIMIT, series.get(0).points().size());
		assertEquals("Nhóm 0", series.get(0).points().get(0).category());
		assertEquals("Doanh thu thuần", series.get(0).name());
	}

	@Test
	void documentsStatusLine() {
		String text = DocumentsDialog.statusLine(ReportFixtures.documents(DAY, DAY, true));
		assertTrue(text.startsWith("Cửa hàng: Toàn chuỗi  ·  2 chứng từ  ·  Doanh thu thuần: "
				+ ReportFormat.money(50_000)), text);
		assertTrue(text.endsWith("chọn khoảng ngày ngắn hơn để xem hết"));
		assertFalse(DocumentsDialog.statusLine(ReportFixtures.documents(DAY, DAY, false)).contains("ngắn hơn"));
	}

	@Test
	void salesPointFixtureSanity() {
		SalesPoint point = ReportFixtures.sales(DAY, false, false, 1, 5).series().get(0);
		assertEquals(DAY, point.from());
	}
}
