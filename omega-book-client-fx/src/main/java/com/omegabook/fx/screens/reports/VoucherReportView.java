package com.omegabook.fx.screens.reports;

import java.util.ArrayList;
import java.util.List;

import com.omegabook.client.export.ReportExcel;
import com.omegabook.client.format.Formats;
import com.omegabook.client.menu.Feature;
import com.omegabook.client.report.ReportFilter;
import com.omegabook.client.report.ReportFormat;
import com.omegabook.common.dto.report.ReportHeader;
import com.omegabook.common.dto.report.VoucherReportDto;
import com.omegabook.common.dto.report.VoucherReportRow;
import com.omegabook.fx.screens.reports.CampaignData.BillGroup;
import com.omegabook.fx.screens.reports.CampaignData.VatRow;
import com.omegabook.fx.ui.Card;
import com.omegabook.fx.ui.Icons;

import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

/**
 * Thống kê voucher (thay {@code VoucherReport_GUI}): ô số, tỉ trọng hoá đơn có / không có mã, tiền voucher đã giảm
 * theo thuế suất, các đợt giảm nhiều nhất và bảng số mã tạo, phát hành, dùng, hết hạn, huỷ của từng đợt trong kỳ.
 * Server không có kỳ so sánh cho báo cáo này.
 */
public final class VoucherReportView extends ReportPage<VoucherReportDto> {

	private final ReportTile withTile = new ReportTile("tile-voucher-bills", "Hoá đơn dùng mã voucher",
			Icons.RECEIPT);
	private final ReportTile discountTile = new ReportTile("tile-voucher-discount", "Tiền voucher đã giảm",
			Icons.MONEY);
	private final ReportTile usedTile = new ReportTile("tile-voucher-used", "Mã đã dùng / phát hành",
			Icons.feature(Feature.VOUCHERS));
	private final List<ReportTile> tiles = List.of(withTile, discountTile, usedTile);
	private final GridPane tileGrid = ReportParts.tiles("voucher-tiles");
	private final ReportChart billChart = ReportChart.pie("voucher-bill-chart");
	private final ReportChart discountChart = ReportChart.bars("voucher-discount-chart", true);
	private final Label chartNote = ReportParts.note("");
	private final Card batchCard;
	private String batchTitle = "";
	private final ReportTable<BillGroup> billTable = new ReportTable<>("voucher-bill-table", false,
			ReportColumn.<BillGroup>text("Hoá đơn", BillGroup::label, 220),
			ReportColumn.<BillGroup>integer("Số hoá đơn", BillGroup::bills).withWidth(100),
			ReportColumn.<BillGroup>percent("Tỉ lệ hoá đơn", BillGroup::billShare).withWidth(110),
			ReportColumn.<BillGroup>money("Doanh số (gồm VAT)", BillGroup::sales).withWidth(150),
			ReportColumn.<BillGroup>money("Trung bình / hoá đơn", BillGroup::average).withWidth(150));
	private final ReportTable<VatRow> vatTable = new ReportTable<>("voucher-vat-table", false,
			ReportColumn.<VatRow>text("Thuế suất", VatRow::label, 160),
			ReportColumn.<VatRow>money("Tiền voucher đã giảm (gồm VAT)", VatRow::amount).withWidth(210));
	private final ReportTable<VoucherReportRow> batchTable = new ReportTable<VoucherReportRow>("voucher-batch-table",
			true, ReportColumn.<VoucherReportRow>text("Mã đợt", VoucherReportRow::batchId, 130),
			ReportColumn.<VoucherReportRow>text("Tên đợt", VoucherReportRow::name, 240),
			ReportColumn.<VoucherReportRow>text("Trạng thái", VoucherReportRow::status, 90),
			ReportColumn.<VoucherReportRow>integer("Mã tạo", VoucherReportRow::created).withWidth(80),
			ReportColumn.<VoucherReportRow>integer("Phát hành", VoucherReportRow::issued).withWidth(90),
			ReportColumn.<VoucherReportRow>integer("Đã dùng", VoucherReportRow::used).withWidth(80),
			ReportColumn.<VoucherReportRow>percent("Tỉ lệ dùng", VoucherReportRow::useRate).withWidth(90),
			ReportColumn.<VoucherReportRow>integer("Hết hạn chưa dùng", VoucherReportRow::expiredUnused)
					.withWidth(130),
			ReportColumn.<VoucherReportRow>integer("Đã huỷ", VoucherReportRow::cancelled).withWidth(80),
			ReportColumn.<VoucherReportRow>money("Tiền giảm", VoucherReportRow::discountAmount),
			ReportColumn.<VoucherReportRow>money("Doanh số hoá đơn có mã (gồm VAT)", VoucherReportRow::salesAmount)
					.withWidth(210),
			ReportColumn.<VoucherReportRow>money("Trung bình / hoá đơn",
					row -> row.billCount() == 0 ? null : row.averageBill()).withWidth(150))
			.defaultSort("Tiền giảm", TableColumn.SortType.DESCENDING);

	public VoucherReportView() {
		super("voucher-report", "Thống kê voucher",
				"Mã voucher phát hành, đã dùng và tiền giảm của từng đợt; hoá đơn có và không có mã",
				Icons.feature(Feature.VOUCHER_REPORT), false);
		billTable.node().getStyleClass().add("short");
		vatTable.node().getStyleClass().add("short");
		vatTable.placeholder("Không có tiền voucher đã giảm trong kỳ");
		batchTable.placeholder("Không có đợt voucher nào có số liệu trong kỳ");

		Card billCard = ReportParts.card("Hoá đơn có và không có mã voucher",
				new VBox(12, billChart.node(), billTable.node()));
		Card vatCard = ReportParts.card("Tiền voucher đã giảm theo thuế suất", vatTable.node());
		Card discountCard = ReportParts.card("Đợt giảm nhiều nhất", new VBox(6, discountChart.node(), chartNote));
		VBox right = new VBox(12, discountCard, vatCard);
		HBox charts = new HBox(12, billCard, right);
		HBox.setHgrow(billCard, Priority.ALWAYS);
		HBox.setHgrow(right, Priority.ALWAYS);
		billCard.setPrefWidth(480);
		right.setPrefWidth(560);
		billCard.setMaxWidth(Double.MAX_VALUE);
		right.setMaxWidth(Double.MAX_VALUE);

		batchCard = ReportParts.card("Các đợt phát hành voucher", batchTable.node());
		ReportParts.layoutTiles(tileGrid, tiles);
		VBox content = ReportParts.column(tileGrid, ReportParts.note(
				"Hoá đơn tính theo ngày thanh toán tại cửa hàng bán, chưa trừ hàng trả. Mã tạo, phát hành, huỷ, hết hạn"
						+ " tính theo ngày xảy ra trong kỳ; tỉ lệ dùng = số lần dùng / số mã phát hành trong kỳ. Lần"
						+ " dùng đã được khôi phục (khách trả cả hoá đơn) không tính."),
				charts, batchCard);
		start(content);
	}

	@Override
	protected String reportTitle() {
		return "Thống kê voucher";
	}

	@Override
	protected String fileName() {
		return "ThongKeVoucher";
	}

	public ReportTable<BillGroup> billTable() {
		return billTable;
	}

	public ReportTable<VatRow> vatTable() {
		return vatTable;
	}

	public ReportTable<VoucherReportRow> batchTable() {
		return batchTable;
	}

	public ReportChart billChart() {
		return billChart;
	}

	public ReportChart discountChart() {
		return discountChart;
	}

	public ReportTile tile(String id) {
		return tiles.stream().filter(t -> t.getId().equals(id)).findFirst().orElseThrow();
	}

	public String batchTitle() {
		return batchTitle;
	}

	private void setBatchTitle(String text) {
		batchTitle = text;
		batchCard.setTitle(text);
	}

	@Override
	protected VoucherReportDto fetch(ReportFilter filter) {
		return api().voucherReport(filter.storeId(), filter.from(), filter.to());
	}

	@Override
	protected ReportHeader header(VoucherReportDto data) {
		return data.header();
	}

	@Override
	protected void setTilesLoading(boolean value) {
		tiles.forEach(tile -> tile.setLoading(value));
	}

	@Override
	protected void clearContent() {
		tiles.forEach(ReportTile::clear);
		billTable.clear();
		vatTable.clear();
		batchTable.clear();
		billChart.clear("");
		discountChart.clear("");
		chartNote.setText("");
		setBatchTitle("Các đợt phát hành voucher");
	}

	@Override
	protected String emptyMessage(VoucherReportDto data) {
		return data.billsWithVoucher() + data.billsWithoutVoucher() == 0 && data.rows().isEmpty()
				? "Không có hoá đơn hay mã voucher nào trong kỳ này"
				: null;
	}

	@Override
	protected void render(VoucherReportDto data, ReportFilter filter) {
		List<BillGroup> groups = CampaignData.voucherGroups(data);
		BillGroup with = groups.get(0);
		withTile.show(Formats.number(with.bills()),
				with.billShare() == null ? "" : ReportFormat.percent(with.billShare()) + " số hoá đơn trong kỳ");
		discountTile.show(ReportFormat.money(data.voucherDiscount()), with.average() == null ? ""
				: "Trung bình hoá đơn có mã: " + ReportFormat.money(data.averageWithVoucher()));
		int issued = data.rows().stream().mapToInt(VoucherReportRow::issued).sum();
		int used = data.rows().stream().mapToInt(VoucherReportRow::used).sum();
		Double rate = issued == 0 ? null : used * 100.0 / issued;
		usedTile.show(Formats.number(used) + " / " + Formats.number(issued),
				rate == null ? "Không có mã phát hành trong kỳ" : "Tỉ lệ dùng " + ReportFormat.percent(rate));

		billTable.show(groups.subList(0, 2), groups.get(2), false);
		billChart.show(CampaignData.billPie(groups), "Chưa có hoá đơn trong kỳ");
		vatTable.show(CampaignData.vatRows(data), new VatRow("Tổng", data.voucherDiscount()), false);
		discountChart.show(CampaignData.voucherChart(data), "Không có đợt nào giảm tiền trong kỳ");
		chartNote.setText(CampaignData.limitNote(
				(int) data.rows().stream().filter(row -> row.discountAmount() > 0).count(), "đợt"));
		batchTable.show(data.rows(), null, false);
		setBatchTitle("Các đợt phát hành voucher: " + ReportFormat.number(data.rows().size())
				+ " đợt  ·  tổng tiền voucher đã giảm " + ReportFormat.money(data.voucherDiscount()));
	}

	@Override
	protected List<ReportExcel.SheetData> sheets(VoucherReportDto data, ReportFilter filter) {
		return List.of(new ReportExcel.SheetData("Voucher",
				List.of(billTable.toExcel("Hoá đơn có và không có mã voucher"),
						vatTable.toExcel("Tiền voucher đã giảm theo thuế suất"),
						batchTable.toExcel("Các đợt phát hành voucher"))));
	}

	@Override
	protected List<String> filterLines(VoucherReportDto current, ReportFilter filter) {
		List<String> lines = new ArrayList<>(super.filterLines(current, filter));
		lines.add("Hoá đơn theo ngày thanh toán, chưa trừ hàng trả; chỉ có số liệu từ giai đoạn 10");
		return lines;
	}
}
