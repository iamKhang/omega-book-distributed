package com.omegabook.fx.screens.reports;

import java.util.List;

import com.omegabook.client.export.ReportExcel;
import com.omegabook.client.export.ReportExcel.Format;
import com.omegabook.client.menu.Feature;
import com.omegabook.client.report.ReportFilter;
import com.omegabook.client.report.SummarySheet;
import com.omegabook.common.dto.report.CustomerFigures;
import com.omegabook.common.dto.report.CustomerReportDto;
import com.omegabook.common.dto.report.DemographicRow;
import com.omegabook.common.dto.report.RankRow;
import com.omegabook.common.dto.report.ReportHeader;
import com.omegabook.common.dto.report.TopCustomerRow;
import com.omegabook.fx.screens.reports.CustomerData.GroupLine;
import com.omegabook.fx.screens.reports.CustomerData.Lines;
import com.omegabook.fx.screens.reports.CustomerData.RankLine;
import com.omegabook.fx.screens.reports.CustomerData.TopLine;
import com.omegabook.fx.screens.reports.SalesData.Tile;
import com.omegabook.fx.ui.Card;
import com.omegabook.fx.ui.Icons;
import com.omegabook.fx.view.Choice;
import com.omegabook.fx.view.FilterChip;

import javafx.scene.control.TabPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

/**
 * Thống kê khách hàng (thay {@code CustomerReport_GUI}): ô số (tỉ lệ hoá đơn có khách thành viên, khách mua, khách
 * mới, khách quay lại, tỉ lệ mua lại, doanh thu / khách) có so sánh, tỉ trọng doanh thu theo hạng, khách mua theo giới
 * tính và nhóm tuổi (thanh xếp chồng, chọn số khách hoặc doanh thu), khách mua nhiều nhất (số điện thoại đã che). Chỉ
 * tính khách thành viên; khách lẻ không vào nhóm nào.
 */
public final class CustomerReportView extends ReportPage<CustomerReportDto> {

	private final ReportTile memberShare = new ReportTile("tile-member-share", "Hoá đơn có khách thành viên",
			Icons.RECEIPT);
	private final ReportTile customers = new ReportTile("tile-customers", "Khách thành viên mua hàng", Icons.PERSON);
	private final ReportTile newCustomers = new ReportTile("tile-new", "Khách mới", Icons.ADD);
	private final ReportTile returning = new ReportTile("tile-returning", "Khách quay lại", Icons.REFRESH);
	private final ReportTile repeat = new ReportTile("tile-repeat", "Tỉ lệ mua lại trong kỳ", Icons.UP);
	private final ReportTile revenue = new ReportTile("tile-revenue-per-customer", "Doanh thu thuần / khách",
			Icons.MONEY);
	private final List<ReportTile> tiles = List.of(memberShare, customers, newCustomers, returning, repeat, revenue);
	private final GridPane tileGrid = ReportParts.tiles("customer-tiles");
	private final FilterChip<Boolean> measure = new FilterChip<>("Biểu đồ theo",
			List.of(new Choice<>("Số khách mua", Boolean.FALSE), new Choice<>("Doanh thu thuần", Boolean.TRUE)));
	private final ReportChart rankChart = ReportChart.pie("customer-rank-chart");
	private final ReportChart demographicChart = ReportChart.stackedBars("customer-demographic-chart", false);
	private final TabPane tabs = ReportParts.tabs("customer-tabs");

	private final ReportTable<RankLine> rankTable = new ReportTable<>("customer-rank-table", true,
			ReportColumn.<RankLine>text("Hạng thành viên (hiện tại)", RankLine::label, 200),
			ReportColumn.<RankLine>integer("Số khách mua", RankLine::customers).withWidth(110),
			ReportColumn.<RankLine>integer("Số hoá đơn", RankLine::bills).withWidth(100),
			ReportColumn.<RankLine>money("Doanh thu thuần", RankLine::revenue).withWidth(140),
			ReportColumn.<RankLine>percent("Tỉ trọng doanh thu", RankLine::share).withWidth(130),
			ReportColumn.<RankLine>money("Trung bình / hoá đơn", RankLine::averageBill).withWidth(150));
	private final ReportTable<GroupLine> demographicTable = new ReportTable<>("customer-demographic-table", true,
			ReportColumn.<GroupLine>text("Giới tính", GroupLine::gender, 100),
			ReportColumn.<GroupLine>text("Nhóm tuổi", GroupLine::ageGroup, 160),
			ReportColumn.<GroupLine>integer("Số khách mua", GroupLine::customers).withWidth(110),
			ReportColumn.<GroupLine>percent("Tỉ lệ khách", GroupLine::customerShare).withWidth(100),
			ReportColumn.<GroupLine>money("Doanh thu thuần", GroupLine::revenue).withWidth(140),
			ReportColumn.<GroupLine>money("Doanh thu / khách", GroupLine::revenuePerCustomer).withWidth(140));
	private final ReportTable<TopLine> topTable = new ReportTable<>("customer-top-table", true,
			ReportColumn.<TopLine>integer("STT", TopLine::no).withWidth(50),
			ReportColumn.<TopLine>text("Tên khách hàng", line -> line.row().name(), 220),
			ReportColumn.<TopLine>text("Số điện thoại", line -> line.row().maskedPhone(), 120),
			ReportColumn.<TopLine>text("Hạng", line -> line.row().rank(), 100),
			ReportColumn.<TopLine>integer("Số hoá đơn", line -> line.row().billCount()).withWidth(100),
			ReportColumn.<TopLine>money("Doanh thu thuần", line -> line.row().netRevenue()).withWidth(140),
			ReportColumn.<TopLine>dateTime("Lần mua gần nhất", line -> line.row().lastPurchaseAt()).withWidth(140));

	public CustomerReportView() {
		super("customer-report", "Thống kê khách hàng",
				"Khách thành viên mua hàng theo hạng, giới tính, tuổi; khách mới, quay lại và mua nhiều nhất",
				Icons.feature(Feature.CUSTOMER_REPORT), true);
		measure.select(Boolean.FALSE);
		measure.setOnChange(this::renderDemographics);
		rankTable.placeholder("Không có khách thành viên mua hàng trong kỳ");
		demographicTable.placeholder("Không có khách thành viên mua hàng trong kỳ");
		topTable.placeholder("Không có khách thành viên mua hàng trong kỳ");

		HBox rankBox = new HBox(16, rankChart.node(), rankTable.node());
		HBox.setHgrow(rankTable.node(), Priority.ALWAYS);
		Card demographicCard = ReportParts.card("Khách mua theo giới tính và nhóm tuổi", demographicChart.node());
		demographicCard.setSubtitle(
				"Giới tính và tuổi tại ngày cuối kỳ; \"Không rõ\": khách chưa có ngày sinh hoặc giới tính");
		demographicCard.actions(measure.node());
		VBox demographicBox = ReportParts.column(demographicCard, demographicTable.node());
		VBox topBox = ReportParts.column(ReportParts.note("Tối đa 20 khách có doanh thu thuần cao nhất trong kỳ; số"
				+ " điện thoại đã che bớt để bảo vệ dữ liệu cá nhân."), topTable.node());
		tabs.getTabs().addAll(ReportParts.tab("customer-tab-rank", "Theo hạng thành viên", rankBox),
				ReportParts.tab("customer-tab-demographic", "Theo giới tính, tuổi", demographicBox),
				ReportParts.tab("customer-tab-top", "Khách mua nhiều nhất", topBox));

		ReportParts.layoutTiles(tileGrid, tiles);
		start(ReportParts.column(tileGrid, ReportParts.note("Chỉ tính khách thành viên (hoá đơn khách lẻ không gắn"
				+ " với khách nào). Khách mới: mua lần đầu trên toàn chuỗi trong kỳ; khách quay lại: đã mua trước kỳ."
				+ " Doanh thu đã trừ hàng trả."), tabs));
	}

	@Override
	protected String reportTitle() {
		return "Thống kê khách hàng";
	}

	@Override
	protected String fileName() {
		return "ThongKeKhachHang";
	}

	public FilterChip<Boolean> measureChip() {
		return measure;
	}

	public ReportChart rankChart() {
		return rankChart;
	}

	public ReportChart demographicChart() {
		return demographicChart;
	}

	public ReportTable<RankLine> rankTable() {
		return rankTable;
	}

	public ReportTable<GroupLine> demographicTable() {
		return demographicTable;
	}

	public ReportTable<TopLine> topTable() {
		return topTable;
	}

	public TabPane tabs() {
		return tabs;
	}

	public ReportTile tile(String id) {
		return tiles.stream().filter(t -> t.getId().equals(id)).findFirst().orElseThrow();
	}

	@Override
	protected CustomerReportDto fetch(ReportFilter filter) {
		return api().customerReport(filter.storeId(), filter.from(), filter.to(), filter.compare());
	}

	@Override
	protected ReportHeader header(CustomerReportDto data) {
		return data.header();
	}

	@Override
	protected void setTilesLoading(boolean value) {
		tiles.forEach(tile -> tile.setLoading(value));
	}

	@Override
	protected void clearContent() {
		tiles.forEach(ReportTile::clear);
		rankTable.clear();
		demographicTable.clear();
		topTable.clear();
		rankChart.clear("");
		demographicChart.clear("");
	}

	@Override
	protected String emptyMessage(CustomerReportDto data) {
		return data.totals().billCount() == 0 ? "Không có hoá đơn nào trong kỳ này" : null;
	}

	@Override
	protected void render(CustomerReportDto data, ReportFilter filter) {
		CustomerFigures now = data.totals();
		CustomerFigures before = data.compareTotals();
		show(memberShare, CustomerData.memberShare(now, before));
		show(customers, CustomerData.customers(now, before));
		show(newCustomers, CustomerData.newCustomers(now, before));
		show(returning, CustomerData.returning(now, before));
		show(repeat, CustomerData.repeat(now, before));
		show(revenue, CustomerData.revenuePerCustomer(now, before));

		List<RankRow> ranks = data.byRank() == null ? List.of() : data.byRank();
		Lines<RankLine> rankLines = CustomerData.rankLines(ranks);
		rankTable.show(rankLines.rows(), rankLines.total(), false);
		rankChart.show(CustomerData.rankPie(rankLines.rows()), "Không có khách thành viên mua hàng trong kỳ");
		renderDemographics(data);
		List<TopCustomerRow> top = data.topCustomers() == null ? List.of() : data.topCustomers();
		topTable.show(CustomerData.topLines(top), null, false);
	}

	private static void show(ReportTile tile, Tile values) {
		tile.show(values.value(), values.detail());
		tile.compare(values.delta());
	}

	/** Đổi "Biểu đồ theo": vẽ lại từ số liệu đang có, không tải lại. */
	private void renderDemographics() {
		CustomerReportDto current = data();
		if (current != null) {
			renderDemographics(current);
		}
	}

	private void renderDemographics(CustomerReportDto data) {
		List<DemographicRow> rows = data.byDemographic() == null ? List.of() : data.byDemographic();
		Lines<GroupLine> lines = CustomerData.groupLines(rows);
		demographicTable.show(lines.rows(), lines.total(), false);
		demographicChart.show(
				CustomerData.demographicSeries(lines.rows(), rows, Boolean.TRUE.equals(measure.value())),
				"Không có khách thành viên mua hàng trong kỳ");
	}

	// ---------------------------------------------------------------- Excel

	@Override
	protected List<ReportExcel.SheetData> sheets(CustomerReportDto data, ReportFilter filter) {
		return List.of(summary(data),
				new ReportExcel.SheetData("Theo hạng", List.of(rankTable.toExcel("Theo hạng thành viên hiện tại"))),
				new ReportExcel.SheetData("Theo giới tính, tuổi",
						List.of(demographicTable.toExcel("Theo giới tính, nhóm tuổi (tuổi tại ngày cuối kỳ)"))),
				new ReportExcel.SheetData("Khách mua nhiều nhất",
						List.of(topTable.toExcel("Khách mua nhiều nhất (số điện thoại đã che)"))));
	}

	static ReportExcel.SheetData summary(CustomerReportDto data) {
		CustomerFigures now = data.totals();
		CustomerFigures before = data.compareTotals();
		boolean comparing = before != null;
		return new SummarySheet(comparing)
				.add("Số hoá đơn", now.billCount(), comparing ? before.billCount() : null, Format.INTEGER)
				.add("Hoá đơn có khách thành viên", now.memberBillCount(),
						comparing ? before.memberBillCount() : null, Format.INTEGER)
				.add("Tỉ lệ hoá đơn có khách thành viên (%)", now.memberBillShare(),
						comparing ? before.memberBillShare() : null, Format.PERCENT)
				.add("Doanh thu thuần", now.netRevenue(), comparing ? before.netRevenue() : null, Format.MONEY)
				.add("Doanh thu thuần của khách thành viên", now.memberNetRevenue(),
						comparing ? before.memberNetRevenue() : null, Format.MONEY)
				.add("Khách thành viên mua hàng", now.customers(), comparing ? before.customers() : null,
						Format.INTEGER)
				.add("Khách mới (mua lần đầu)", now.newCustomers(), comparing ? before.newCustomers() : null,
						Format.INTEGER)
				.add("Khách quay lại (đã mua trước kỳ)", now.returningCustomers(),
						comparing ? before.returningCustomers() : null, Format.INTEGER)
				.add("Khách mua từ 2 hoá đơn", now.repeatCustomers(), comparing ? before.repeatCustomers() : null,
						Format.INTEGER)
				.add("Tỉ lệ mua lại (%)", now.repeatRate(), comparing ? before.repeatRate() : null, Format.PERCENT)
				.add("Doanh thu thuần / khách", now.revenuePerCustomer(),
						comparing ? before.revenuePerCustomer() : null, Format.MONEY)
				.sheet();
	}
}
