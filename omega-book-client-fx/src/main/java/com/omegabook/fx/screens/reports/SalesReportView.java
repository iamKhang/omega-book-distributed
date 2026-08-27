package com.omegabook.fx.screens.reports;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import com.omegabook.client.export.ReportExcel;
import com.omegabook.client.export.ReportExcel.Format;
import com.omegabook.client.menu.Feature;
import com.omegabook.client.report.ReportFilter;
import com.omegabook.client.report.ReportFormat;
import com.omegabook.client.report.ReportPeriod;
import com.omegabook.client.report.SummarySheet;
import com.omegabook.common.dto.report.ReportHeader;
import com.omegabook.common.dto.report.SalesFigures;
import com.omegabook.common.dto.report.SalesPoint;
import com.omegabook.common.dto.report.SalesReportDto;
import com.omegabook.common.enums.ReportGrouping;
import com.omegabook.fx.screens.reports.SalesData.Line;
import com.omegabook.fx.screens.reports.SalesData.PaymentLine;
import com.omegabook.fx.screens.reports.SalesData.Tile;
import com.omegabook.fx.screens.reports.SalesData.VatLine;
import com.omegabook.fx.ui.Card;
import com.omegabook.fx.ui.Icons;
import com.omegabook.fx.view.Choice;
import com.omegabook.fx.view.FilterChip;

import javafx.scene.control.Label;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

/**
 * Thống kê doanh thu (thay {@code SalesReport_GUI}): ô số chính kèm so sánh, biểu đồ cột doanh thu thuần theo
 * ngày/tuần/tháng (cột kỳ so sánh bên cạnh), bảng theo thời gian với đủ chuỗi tiền hàng → giảm giá → hàng trả → VAT →
 * doanh thu thuần → lợi nhuận gộp, bảng theo cửa hàng, theo thuế suất và phần thanh toán. Bấm vào cột biểu đồ hoặc mở
 * một dòng của bảng theo thời gian để xem các chứng từ của khoảng ngày đó.
 */
public final class SalesReportView extends ReportPage<SalesReportDto> {

	private final FilterChip<ReportGrouping> grouping = new FilterChip<>("Nhóm theo",
			List.of(new Choice<>(ReportGrouping.DAY.displayName(), ReportGrouping.DAY),
					new Choice<>(ReportGrouping.WEEK.displayName(), ReportGrouping.WEEK),
					new Choice<>(ReportGrouping.MONTH.displayName(), ReportGrouping.MONTH)));
	private final ReportTile revenue = new ReportTile("tile-revenue", "Doanh thu thuần (chưa VAT)", Icons.MONEY);
	private final ReportTile bills = new ReportTile("tile-bills", "Số hoá đơn", Icons.RECEIPT);
	private final ReportTile average = new ReportTile("tile-average", "Trung bình / hoá đơn", Icons.RECEIPT);
	private final ReportTile quantity = new ReportTile("tile-quantity", "Số lượng / hoá đơn", Icons.WIDGETS);
	private final ReportTile returns = new ReportTile("tile-returns", "Hàng bán bị trả lại", Icons.RETURN);
	private final ReportTile profit = new ReportTile("tile-profit", "Lợi nhuận gộp", Icons.UP);
	private final List<ReportTile> tiles = List.of(revenue, bills, average, quantity, returns, profit);
	private final GridPane tileGrid = ReportParts.tiles("sales-tiles");
	private final Label warning = ReportParts.warning("sales-warning");
	private final ReportChart chart = ReportChart.columns("sales-chart", true).onClick(this::openPoint);
	private final ReportChart paymentChart = ReportChart.pie("sales-payment-chart");
	private final Card chartCard;
	private final TabPane tabs = ReportParts.tabs("sales-tabs");
	private final Tab storeTab;

	private final ReportTable<Line> periodTable = new ReportTable<>("sales-period-table", true,
			figureColumns("Thời gian", true));
	private final ReportTable<Line> storeTable = new ReportTable<>("sales-store-table", true,
			figureColumns("Cửa hàng", false));
	private final ReportTable<VatLine> vatTable = new ReportTable<>("sales-vat-table", false,
			ReportColumn.<VatLine>text("Thuế suất", VatLine::label, 160),
			ReportColumn.<VatLine>money("Doanh số thuần (gồm VAT)", VatLine::netSalesAmount).withWidth(170),
			ReportColumn.<VatLine>money("Doanh thu chưa thuế", VatLine::netRevenue).withWidth(160),
			ReportColumn.<VatLine>money("Tiền thuế GTGT", VatLine::vat).withWidth(140));
	private final ReportTable<PaymentLine> paymentTable = new ReportTable<>("sales-payment-table", false,
			ReportColumn.<PaymentLine>text("Khoản", PaymentLine::label, 420),
			ReportColumn.<PaymentLine>integer("Số chứng từ", PaymentLine::count).withWidth(110),
			ReportColumn.<PaymentLine>money("Số tiền (gồm VAT)", PaymentLine::amount).withWidth(160));

	/** Khoảng ngày lần gần nhất tự chọn cách nhóm (đổi kỳ thì chọn lại cách nhóm hợp với độ dài kỳ). */
	private ReportPeriod.Range groupedRange;

	public SalesReportView() {
		super("sales-report", "Thống kê doanh thu",
				"Doanh thu, hoá đơn, hàng trả, thuế và thanh toán theo kỳ; bấm vào cột hoặc mở một dòng để xem chứng từ",
				Icons.feature(Feature.SALES_REPORT), true);
		grouping.select(ReportGrouping.DAY);
		grouping.setOnChange(this::reload);
		filterBar.addExtras(grouping.node());

		chart.chart().getStyleClass().add("ob-compare-chart");
		periodTable.placeholder("Không có số liệu trong kỳ").onOpen(line -> {
			if (line.point() != null) {
				openDocuments(line.point().from(), line.point().to());
			}
		});
		storeTable.placeholder("Không có số liệu trong kỳ");
		vatTable.node().getStyleClass().add("short");
		paymentTable.node().getStyleClass().add("short");

		chartCard = ReportParts.card("Doanh thu thuần", chart.node());
		chartCard.setSubtitle("Bấm vào cột để xem các chứng từ của khoảng ngày");
		chartCard.setId("sales-chart-card");

		Tab periodTab = ReportParts.tab("sales-tab-period", "Theo thời gian", periodTable.node());
		storeTab = ReportParts.tab("sales-tab-store", "Theo cửa hàng", storeTable.node());
		Tab vatTab = ReportParts.tab("sales-tab-vat", "Thuế GTGT", vatTable.node());
		HBox payment = new HBox(16, paymentChart.node(), paymentTable.node());
		HBox.setHgrow(paymentTable.node(), Priority.ALWAYS);
		Tab paymentTab = ReportParts.tab("sales-tab-payment", "Thanh toán", payment);
		tabs.getTabs().addAll(periodTab, vatTab, paymentTab);

		tiles.forEach(tile -> tile.setVisible(true));
		ReportParts.layoutTiles(tileGrid, tiles);
		VBox content = ReportParts.column(tileGrid, warning, chartCard, tabs);
		start(content);
	}

	/** Các cột của chuỗi số liệu (mục 3.1 tài liệu thống kê). */
	@SuppressWarnings("unchecked")
	private static ReportColumn<Line>[] figureColumns(String labelName, boolean withCompare) {
		List<ReportColumn<Line>> columns = new ArrayList<>();
		columns.add(ReportColumn.text(labelName, Line::label, 170));
		columns.add(ReportColumn.integer("Số hoá đơn", line -> line.figures().billCount()));
		columns.add(ReportColumn.money("Tiền hàng", line -> line.figures().grossAmount()));
		columns.add(ReportColumn.money("Giảm giá sản phẩm", line -> line.figures().productDiscount()));
		columns.add(ReportColumn.money("Giảm giá hoá đơn", line -> line.figures().orderDiscount()));
		columns.add(ReportColumn.money("Giảm voucher", line -> line.figures().voucherDiscount()));
		columns.add(ReportColumn.money("Doanh số bán", line -> line.figures().salesAmount()));
		columns.add(ReportColumn.money("Hàng trả", line -> line.figures().returnAmount()));
		columns.add(ReportColumn.money("Hàng giao khi đổi", line -> line.figures().exchangeAmount()));
		columns.add(ReportColumn.money("Doanh số thuần", line -> line.figures().netSalesAmount()));
		columns.add(ReportColumn.money("Thuế GTGT", line -> line.figures().vat()));
		columns.add(ReportColumn.money("Doanh thu thuần", line -> line.figures().netRevenue()));
		columns.add(ReportColumn.<Line>money("Giá vốn", line -> line.figures().cost()).profitOnly());
		columns.add(ReportColumn.<Line>money("Lợi nhuận gộp", line -> line.figures().grossProfit()).profitOnly());
		columns.add(
				ReportColumn.<Line>percent("% lợi nhuận gộp", line -> line.figures().grossMargin()).profitOnly());
		columns.add(ReportColumn.<Line>money("Doanh thu chưa có giá vốn", line -> line.figures().uncostedRevenue())
				.withWidth(170).profitOnly());
		if (withCompare) {
			columns.add(ReportColumn.<Line>text("Kỳ so sánh", Line::compareLabel, 170).compareOnly()
					.whenEmpty("Không có ngày tương ứng"));
			columns.add(ReportColumn.<Line>money("Doanh thu thuần kỳ so sánh",
					line -> line.compare() == null ? null : line.compare().netRevenue()).withWidth(170)
					.compareOnly());
			columns.add(ReportColumn.<Line>percent("Thay đổi doanh thu thuần", Line::revenueChange).withWidth(150)
					.compareOnly());
		}
		return columns.toArray(ReportColumn[]::new);
	}

	@Override
	protected String reportTitle() {
		return "Thống kê doanh thu";
	}

	@Override
	protected String fileName() {
		return "ThongKeDoanhThu";
	}

	public FilterChip<ReportGrouping> groupingChip() {
		return grouping;
	}

	public ReportChart chart() {
		return chart;
	}

	public ReportChart paymentChart() {
		return paymentChart;
	}

	public ReportTable<Line> periodTable() {
		return periodTable;
	}

	public ReportTable<Line> storeTable() {
		return storeTable;
	}

	public ReportTable<VatLine> vatTable() {
		return vatTable;
	}

	public ReportTable<PaymentLine> paymentTable() {
		return paymentTable;
	}

	public TabPane tabs() {
		return tabs;
	}

	public ReportTile tile(String id) {
		return tiles.stream().filter(t -> t.getId().equals(id)).findFirst().orElseThrow();
	}

	/** Đổi kỳ thì chọn lại cách nhóm hợp với độ dài kỳ (người dùng vẫn đổi được sau đó). */
	@Override
	protected void reload() {
		ReportPeriod.Range range = filterBar.range();
		if (range != null && !range.equals(groupedRange)) {
			groupedRange = range;
			grouping.select(range.suggestedGrouping());
		}
		super.reload();
	}

	@Override
	protected SalesReportDto fetch(ReportFilter filter) {
		ReportGrouping chosen = grouping.value();
		return api().salesReport(filter.storeId(), filter.from(), filter.to(), filter.compare(),
				chosen == null ? ReportGrouping.DAY : chosen);
	}

	@Override
	protected ReportHeader header(SalesReportDto data) {
		return data.header();
	}

	@Override
	protected void setTilesLoading(boolean value) {
		tiles.forEach(tile -> tile.setLoading(value));
	}

	@Override
	protected void clearContent() {
		tiles.forEach(ReportTile::clear);
		ReportParts.warn(warning, null);
		chartCard.setTitle("Doanh thu thuần");
		chart.clear("");
		paymentChart.clear("");
		periodTable.clear();
		storeTable.clear();
		vatTable.clear();
		paymentTable.clear();
		ReportParts.showTab(tabs, storeTab, 1, false);
	}

	@Override
	protected String emptyMessage(SalesReportDto data) {
		SalesFigures totals = data.totals();
		return totals.billCount() == 0 && totals.returnCount() == 0
				? "Không có hoá đơn hay đơn đổi trả nào trong kỳ này"
				: null;
	}

	@Override
	protected void render(SalesReportDto data, ReportFilter filter) {
		boolean profitVisible = data.header().profitVisible();
		boolean comparing = data.compareTotals() != null;
		SalesFigures now = data.totals();
		SalesFigures before = data.compareTotals();
		show(revenue, SalesData.revenue(now, before));
		show(bills, SalesData.bills(now, before));
		show(average, SalesData.average(now, before));
		show(quantity, SalesData.quantity(now, before));
		show(returns, SalesData.returns(now, before));
		Tile profitTile = profitVisible ? SalesData.profit(now, before) : null;
		if (profitTile == null) {
			profit.clear();
		} else {
			show(profit, profitTile);
		}
		if (profit.isVisible() != profitVisible) {
			profit.setVisible(profitVisible);
			ReportParts.layoutTiles(tileGrid, tiles);
		}
		ReportParts.warn(warning, SalesData.uncostedWarning(now, profitVisible));

		chartCard.setTitle("Doanh thu thuần theo " + data.grouping().displayName().toLowerCase(Locale.ROOT));
		chart.show(SalesData.chartSeries(data, filter.compare()), "Không có doanh thu trong kỳ");
		periodTable.show(SalesData.periodLines(data), SalesData.totalLine(data), profitVisible, comparing);

		List<Line> stores = SalesData.storeLines(data);
		if (stores.isEmpty()) {
			storeTable.clear();
		} else {
			storeTable.show(stores, new Line("Tổng", null, now, null, null), profitVisible);
		}
		ReportParts.showTab(tabs, storeTab, 1, !stores.isEmpty());
		vatTable.show(SalesData.vatLines(data), SalesData.vatTotal(data), false);
		paymentTable.show(SalesData.paymentLines(data), null, false);
		paymentChart.show(SalesData.paymentSeries(data), "Chưa có hoá đơn trong kỳ");
	}

	private static void show(ReportTile tile, Tile values) {
		tile.show(values.value(), values.detail());
		tile.compare(values.delta());
	}

	private void openPoint(int index) {
		SalesReportDto current = data();
		if (current != null && index >= 0 && index < current.series().size()) {
			SalesPoint point = current.series().get(index);
			openDocuments(point.from(), point.to());
		}
	}

	private void openDocuments(LocalDate from, LocalDate to) {
		ReportFilter filter = loadedFilter();
		if (filter != null) {
			DocumentsDialog.open(this, filter.storeId(), from, to);
		}
	}

	// ---------------------------------------------------------------- Excel

	@Override
	protected List<ReportExcel.SheetData> sheets(SalesReportDto data, ReportFilter filter) {
		List<ReportExcel.SheetData> sheets = new ArrayList<>();
		sheets.add(summary(data));
		sheets.add(new ReportExcel.SheetData("Theo thời gian", List.of(
				periodTable.toExcel("Theo " + data.grouping().displayName().toLowerCase(Locale.ROOT)))));
		if (tabs.getTabs().contains(storeTab)) {
			sheets.add(new ReportExcel.SheetData("Theo cửa hàng", List.of(storeTable.toExcel(null))));
		}
		sheets.add(new ReportExcel.SheetData("Thuế GTGT", List.of(vatTable.toExcel(null))));
		sheets.add(new ReportExcel.SheetData("Thanh toán", List.of(paymentTable.toExcel(null))));
		return sheets;
	}

	/** Bảng chỉ tiêu: kỳ này, kỳ so sánh và % thay đổi (khi có so sánh). */
	static ReportExcel.SheetData summary(SalesReportDto data) {
		SalesFigures now = data.totals();
		SalesFigures before = data.compareTotals();
		boolean comparing = before != null;
		SummarySheet sheet = new SummarySheet(comparing);
		sheet.add("Doanh thu thuần (chưa VAT)", now.netRevenue(), comparing ? before.netRevenue() : null, Format.MONEY)
				.add("Doanh số thuần (gồm VAT)", now.netSalesAmount(), comparing ? before.netSalesAmount() : null,
						Format.MONEY)
				.add("Doanh số bán (gồm VAT)", now.salesAmount(), comparing ? before.salesAmount() : null,
						Format.MONEY)
				.add("Số hoá đơn", now.billCount(), comparing ? before.billCount() : null, Format.INTEGER)
				.add("Trung bình một hoá đơn (gồm VAT)", now.averageBill(), comparing ? before.averageBill() : null,
						Format.MONEY)
				.add("Số lượng trung bình một hoá đơn", now.averageQuantity(),
						comparing ? before.averageQuantity() : null, Format.DECIMAL)
				.add("Hàng bán bị trả lại (gồm VAT)", now.returnAmount(), comparing ? before.returnAmount() : null,
						Format.MONEY)
				.add("Hàng trả trên doanh số bán (%)", ReportFormat.share(now.returnAmount(), now.salesAmount()),
						comparing ? ReportFormat.share(before.returnAmount(), before.salesAmount()) : null,
						Format.PERCENT);
		if (data.header().profitVisible()) {
			sheet.add("Giá vốn", now.cost(), comparing ? before.cost() : null, Format.MONEY)
					.add("Lợi nhuận gộp", now.grossProfit(), comparing ? before.grossProfit() : null, Format.MONEY)
					.add("Tỉ suất lợi nhuận gộp (%)", now.grossMargin(), comparing ? before.grossMargin() : null,
							Format.PERCENT)
					.add("Doanh thu chưa có giá vốn", now.uncostedRevenue(),
							comparing ? before.uncostedRevenue() : null, Format.MONEY);
		}
		return sheet.sheet();
	}
}
