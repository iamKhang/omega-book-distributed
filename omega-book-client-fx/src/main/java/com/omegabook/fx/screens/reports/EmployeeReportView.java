package com.omegabook.fx.screens.reports;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import com.omegabook.client.export.ReportExcel;
import com.omegabook.client.format.Formats;
import com.omegabook.client.menu.Feature;
import com.omegabook.client.report.ReportFilter;
import com.omegabook.client.report.ReportFormat;
import com.omegabook.common.dto.report.CashierRow;
import com.omegabook.common.dto.report.EmployeeReportDto;
import com.omegabook.common.dto.report.ReportHeader;
import com.omegabook.common.dto.report.SellerRow;
import com.omegabook.fx.ui.Card;
import com.omegabook.fx.ui.Icons;

import javafx.scene.control.Label;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.VBox;

/**
 * Thống kê nhân viên (thay {@code EmployeeReport_GUI}): số liệu bán hàng theo người bán (sắp theo tên, không xếp
 * hạng), biểu đồ doanh thu thuần từng người, ca thu ngân (chỉ khi có quyền xem quỹ tiền mặt: server trả
 * {@code cashiers = null} nếu không). Server không có kỳ so sánh cho báo cáo này.
 */
public final class EmployeeReportView extends ReportPage<EmployeeReportDto> {

	private final ReportTile sellersTile = new ReportTile("tile-employee-sellers", "Người bán có hoá đơn",
			Icons.PERSON);
	private final ReportTile billsTile = new ReportTile("tile-employee-bills", "Số hoá đơn", Icons.RECEIPT);
	private final ReportTile revenueTile = new ReportTile("tile-employee-revenue", "Doanh thu thuần", Icons.MONEY);
	private final List<ReportTile> tiles = List.of(sellersTile, billsTile, revenueTile);
	private final GridPane tileGrid = ReportParts.tiles("employee-tiles");
	private final ReportChart chart = ReportChart.bars("employee-chart", true);
	private final Label sellerTotals = ReportParts.note("");
	private final TabPane tabs = ReportParts.tabs("employee-tabs");
	private final Tab cashierTab;

	private final ReportTable<SellerRow> sellerTable = new ReportTable<SellerRow>("employee-seller-table", true,
			ReportColumn.<SellerRow>text("Mã nhân viên", SellerRow::employeeId, 110),
			ReportColumn.<SellerRow>text("Nhân viên", SellerRow::name, 200),
			ReportColumn.<SellerRow>text("Cửa hàng", SellerRow::storeName, 160),
			ReportColumn.<SellerRow>integer("Số ngày có bán", SellerRow::activeDays).withWidth(110),
			ReportColumn.<SellerRow>integer("Số hoá đơn", SellerRow::billCount).withWidth(100),
			ReportColumn.<SellerRow>money("Doanh số bán (gồm VAT)", SellerRow::salesAmount).withWidth(160),
			ReportColumn.<SellerRow>money("Trung bình / hoá đơn", SellerRow::averageBill).withWidth(150),
			ReportColumn.<SellerRow>decimal("SL / hoá đơn", SellerRow::averageQuantity).withWidth(100),
			ReportColumn.<SellerRow>money("Giảm giá đã cho", SellerRow::discountAmount).withWidth(140),
			ReportColumn.<SellerRow>money("Hàng trả (gồm VAT)", SellerRow::returnAmount).withWidth(140),
			ReportColumn.<SellerRow>money("Doanh thu thuần", SellerRow::netRevenue).withWidth(140),
			ReportColumn.<SellerRow>money("Lợi nhuận gộp", SellerRow::grossProfit).withWidth(140).profitOnly());
	private final ReportTable<CashierRow> cashierTable = new ReportTable<CashierRow>("employee-cashier-table", true,
			ReportColumn.<CashierRow>text("Mã nhân viên", CashierRow::employeeId, 110),
			ReportColumn.<CashierRow>text("Nhân viên", CashierRow::name, 200),
			ReportColumn.<CashierRow>text("Cửa hàng", CashierRow::storeName, 160),
			ReportColumn.<CashierRow>integer("Số ca đã mở", CashierRow::sessions).withWidth(100),
			ReportColumn.<CashierRow>integer("Số ca đã kết", CashierRow::closedSessions).withWidth(100),
			ReportColumn.<CashierRow>money("Tổng tiền thừa", CashierRow::overage).withWidth(140),
			ReportColumn.<CashierRow>money("Tổng tiền thiếu", CashierRow::shortage).withWidth(140),
			ReportColumn.<CashierRow>integer("Số ca lệch quá ngưỡng", CashierRow::overThreshold).withWidth(150));

	public EmployeeReportView() {
		super("employee-report", "Thống kê nhân viên", "Bán hàng theo người bán và ca thu ngân trong kỳ",
				Icons.feature(Feature.EMPLOYEE_REPORT), false);
		sellerTable.placeholder("Không có nhân viên nào bán hàng trong kỳ");
		cashierTable.placeholder("Không có ca thu ngân nào trong kỳ");
		sellerTotals.setId("employee-seller-totals");

		Card chartCard = ReportParts.card("Doanh thu thuần theo người bán", chart.node());
		chartCard.setSubtitle("Sắp theo tên, không xếp hạng");
		VBox sellerBox = ReportParts.column(ReportParts.note("Sắp theo tên, không xếp hạng: đọc kèm số ngày có bán"
				+ " và cửa hàng. Hàng trả, đổi hàng tính cho người bán hoá đơn gốc, vào ngày duyệt; doanh thu thuần"
				+ " chưa gồm VAT."), sellerTable.node(), sellerTotals);
		VBox cashierBox = ReportParts.column(ReportParts.note("Ca thu ngân theo ngày làm việc của ca; tiền thiếu ghi"
				+ " số dương. Ngưỡng lệch là ngưỡng của từng cửa hàng."), cashierTable.node());
		tabs.getTabs().add(ReportParts.tab("employee-tab-sellers", "Người bán", sellerBox));
		cashierTab = ReportParts.tab("employee-tab-cashiers", "Ca thu ngân", cashierBox);

		ReportParts.layoutTiles(tileGrid, tiles);
		start(ReportParts.column(tileGrid, chartCard, tabs));
	}

	@Override
	protected String reportTitle() {
		return "Thống kê nhân viên";
	}

	@Override
	protected String fileName() {
		return "ThongKeNhanVien";
	}

	public ReportTable<SellerRow> sellerTable() {
		return sellerTable;
	}

	public ReportTable<CashierRow> cashierTable() {
		return cashierTable;
	}

	public ReportChart chart() {
		return chart;
	}

	public TabPane tabs() {
		return tabs;
	}

	public String sellerTotalsText() {
		return sellerTotals.getText();
	}

	public ReportTile tile(String id) {
		return tiles.stream().filter(t -> t.getId().equals(id)).findFirst().orElseThrow();
	}

	@Override
	protected EmployeeReportDto fetch(ReportFilter filter) {
		return api().employeeReport(filter.storeId(), filter.from(), filter.to());
	}

	@Override
	protected ReportHeader header(EmployeeReportDto data) {
		return data.header();
	}

	@Override
	protected void setTilesLoading(boolean value) {
		tiles.forEach(tile -> tile.setLoading(value));
	}

	@Override
	protected void clearContent() {
		tiles.forEach(ReportTile::clear);
		chart.clear("");
		sellerTable.clear();
		cashierTable.clear();
		sellerTotals.setText("");
		ReportParts.showTab(tabs, cashierTab, 1, false);
	}

	@Override
	protected String emptyMessage(EmployeeReportDto data) {
		return data.sellers() == null || data.sellers().isEmpty() ? "Không có nhân viên nào bán hàng trong kỳ này"
				: null;
	}

	@Override
	protected void render(EmployeeReportDto data, ReportFilter filter) {
		boolean profit = data.header().profitVisible();
		List<SellerRow> sellers = data.sellers() == null ? List.of() : data.sellers();
		int bills = sellers.stream().mapToInt(SellerRow::billCount).sum();
		double revenue = sellers.stream().mapToDouble(SellerRow::netRevenue).sum();
		sellersTile.show(Formats.number(sellers.stream().map(SellerRow::employeeId).distinct().count()),
				Formats.number(sellers.size()) + " dòng người bán × cửa hàng");
		billsTile.show(Formats.number(bills),
				"Doanh số bán: " + ReportFormat.money(sellers.stream().mapToDouble(SellerRow::salesAmount).sum()));
		revenueTile.show(ReportFormat.money(revenue), profit ? "Lợi nhuận gộp: " + ReportFormat.money(
				sellers.stream().mapToDouble(row -> row.grossProfit() == null ? 0 : row.grossProfit()).sum()) : "");

		chart.show(chartSeries(sellers, data.header().allStores()), "Không có doanh thu trong kỳ");
		sellerTable.show(sellers, null, profit);
		sellerTotals.setText(sellerTotals(sellers, profit));
		if (data.cashiers() != null) {
			cashierTable.show(data.cashiers(), null, false);
		} else {
			cashierTable.clear();
		}
		ReportParts.showTab(tabs, cashierTab, 1, data.cashiers() != null);
	}

	/** Doanh thu thuần từng người bán theo tên (xem nhiều cửa hàng thì ghi kèm cửa hàng). */
	static List<ReportChart.Series> chartSeries(List<SellerRow> sellers, boolean withStore) {
		List<ChartPoint> points = new ArrayList<>();
		List<SellerRow> sorted = sellers.stream()
				.sorted(Comparator.comparing((SellerRow row) -> row.name() == null ? "" : row.name(),
						String.CASE_INSENSITIVE_ORDER).thenComparing(row -> String.valueOf(row.storeName())))
				.toList();
		for (SellerRow row : sorted) {
			String name = Formats.text(row.name()) + (withStore && row.storeName() != null ? " · " + row.storeName()
					: "");
			points.add(new ChartPoint(name, row.netRevenue(), name + "\nDoanh thu thuần: "
					+ ReportFormat.money(row.netRevenue()) + "\n" + Formats.number(row.billCount()) + " hoá đơn"));
		}
		return List.of(new ReportChart.Series("Doanh thu thuần", ChartPoint.uniqueCategories(points)));
	}

	/** Dòng tổng dưới bảng người bán (cũng ghi vào đầu file Excel). */
	static String sellerTotals(List<SellerRow> sellers, boolean profit) {
		int bills = 0;
		double revenue = 0;
		double grossProfit = 0;
		for (SellerRow row : sellers) {
			bills += row.billCount();
			revenue += row.netRevenue();
			grossProfit += row.grossProfit() == null ? 0 : row.grossProfit();
		}
		return ReportFormat.number(sellers.size()) + " dòng  ·  Số hoá đơn: " + ReportFormat.number(bills)
				+ "  ·  Doanh thu thuần: " + ReportFormat.money(revenue)
				+ (profit ? "  ·  Lợi nhuận gộp: " + ReportFormat.money(grossProfit) : "");
	}

	@Override
	protected List<ReportExcel.SheetData> sheets(EmployeeReportDto data, ReportFilter filter) {
		List<ReportExcel.SheetData> sheets = new ArrayList<>();
		sheets.add(new ReportExcel.SheetData("Người bán", List.of(sellerTable.toExcel(null))));
		if (data.cashiers() != null) {
			sheets.add(new ReportExcel.SheetData("Ca thu ngân", List.of(cashierTable.toExcel(null))));
		}
		return sheets;
	}

	@Override
	protected List<String> filterLines(EmployeeReportDto current, ReportFilter filter) {
		List<String> lines = new ArrayList<>(super.filterLines(current, filter));
		lines.add(sellerTotals.getText().trim());
		if (current.cashiers() == null) {
			lines.add("Không có số liệu ca thu ngân (cần quyền xem quỹ tiền mặt)");
		}
		return lines;
	}
}
