package com.omegabook.fx.screens.reports;

import java.util.ArrayList;
import java.util.List;

import com.omegabook.client.export.ReportExcel;
import com.omegabook.client.format.Formats;
import com.omegabook.client.menu.Feature;
import com.omegabook.client.report.ReportFilter;
import com.omegabook.client.report.ReportFormat;
import com.omegabook.common.dto.report.PromotionReportDto;
import com.omegabook.common.dto.report.PromotionReportRow;
import com.omegabook.common.dto.report.ReportHeader;
import com.omegabook.common.enums.PromotionKind;
import com.omegabook.fx.screens.reports.CampaignData.BillGroup;
import com.omegabook.fx.ui.Card;
import com.omegabook.fx.ui.Icons;

import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

/**
 * Thống kê khuyến mãi (thay {@code PromotionReport_GUI}): ô số, tỉ trọng hoá đơn có / không có khuyến mãi, các chương
 * trình giảm nhiều nhất, bảng hiệu quả từng chương trình trong kỳ. Server không có kỳ so sánh cho báo cáo này.
 */
public final class PromotionReportView extends ReportPage<PromotionReportDto> {

	private final ReportTile withTile = new ReportTile("tile-promotion-bills", "Hoá đơn có khuyến mãi",
			Icons.RECEIPT);
	private final ReportTile discountTile = new ReportTile("tile-promotion-discount", "Tổng tiền giảm", Icons.MONEY);
	private final ReportTile programTile = new ReportTile("tile-promotion-programs", "Chương trình có hoá đơn",
			Icons.feature(Feature.PROMOTIONS));
	private final List<ReportTile> tiles = List.of(withTile, discountTile, programTile);
	private final GridPane tileGrid = ReportParts.tiles("promotion-tiles");
	private final ReportChart billChart = ReportChart.pie("promotion-bill-chart");
	private final ReportChart discountChart = ReportChart.bars("promotion-discount-chart", true);
	private final Label chartNote = ReportParts.note("");
	private final Card programCard;
	private String programTitle = "";
	private final ReportTable<BillGroup> billTable = new ReportTable<>("promotion-bill-table", false,
			ReportColumn.<BillGroup>text("Hoá đơn", BillGroup::label, 220),
			ReportColumn.<BillGroup>integer("Số hoá đơn", BillGroup::bills).withWidth(100),
			ReportColumn.<BillGroup>percent("Tỉ lệ hoá đơn", BillGroup::billShare).withWidth(110),
			ReportColumn.<BillGroup>money("Doanh số (gồm VAT)", BillGroup::sales).withWidth(150),
			ReportColumn.<BillGroup>money("Trung bình / hoá đơn", BillGroup::average).withWidth(150));
	private final ReportTable<PromotionReportRow> promotionTable = new ReportTable<PromotionReportRow>(
			"promotion-table", true,
			ReportColumn.<PromotionReportRow>text("Mã chương trình", PromotionReportRow::promotionId, 120),
			ReportColumn.<PromotionReportRow>text("Tên chương trình", PromotionReportRow::name, 260),
			ReportColumn.<PromotionReportRow>text("Loại", PromotionReportRow::kind, 130),
			ReportColumn.<PromotionReportRow>integer("Số hoá đơn", PromotionReportRow::billCount).withWidth(100),
			ReportColumn.<PromotionReportRow>integer("Số lượng hàng",
					row -> row.kind() == PromotionKind.ORDER ? null : row.quantity()).withWidth(110),
			ReportColumn.<PromotionReportRow>money("Tiền giảm", PromotionReportRow::discountAmount),
			ReportColumn.<PromotionReportRow>money("Doanh số được giảm (gồm VAT)", PromotionReportRow::salesAmount)
					.withWidth(190),
			ReportColumn.<PromotionReportRow>money("Trung bình / hoá đơn", PromotionReportRow::averagePerBill)
					.withWidth(150))
			.defaultSort("Tiền giảm", TableColumn.SortType.DESCENDING);

	public PromotionReportView() {
		super("promotion-report", "Thống kê khuyến mãi",
				"Hiệu quả từng chương trình trong kỳ, hoá đơn có và không có khuyến mãi",
				Icons.feature(Feature.PROMOTION_REPORT), false);
		billTable.node().getStyleClass().add("short");
		promotionTable.placeholder("Không có chương trình khuyến mãi nào được dùng trong kỳ");

		Card billCard = ReportParts.card("Hoá đơn có và không có khuyến mãi",
				new VBox(12, billChart.node(), billTable.node()));
		VBox discountBox = new VBox(6, discountChart.node(), chartNote);
		Card discountCard = ReportParts.card("Chương trình giảm nhiều nhất", discountBox);
		HBox charts = new HBox(12, billCard, discountCard);
		HBox.setHgrow(billCard, Priority.ALWAYS);
		HBox.setHgrow(discountCard, Priority.ALWAYS);
		billCard.setMaxWidth(Double.MAX_VALUE);
		discountCard.setMaxWidth(Double.MAX_VALUE);
		billCard.setPrefWidth(480);
		discountCard.setPrefWidth(560);

		programCard = ReportParts.card("Các chương trình khuyến mãi", promotionTable.node());
		programCard.setId("promotion-program-card");
		ReportParts.layoutTiles(tileGrid, tiles);
		VBox content = ReportParts.column(tileGrid, ReportParts.note(
				"Số liệu theo ngày thanh toán hoá đơn, chưa trừ hàng trả. Chỉ có từ khi hoá đơn ghi chương trình"
						+ " khuyến mãi (giai đoạn 6); hoá đơn cũ hơn tính là không có khuyến mãi. Doanh số được giảm:"
						+ " của các dòng được giảm (khuyến mãi sản phẩm) hoặc của cả hoá đơn (khuyến mãi hoá đơn)."),
				charts, programCard);
		start(content);
	}

	@Override
	protected String reportTitle() {
		return "Thống kê khuyến mãi";
	}

	@Override
	protected String fileName() {
		return "ThongKeKhuyenMai";
	}

	public ReportTable<BillGroup> billTable() {
		return billTable;
	}

	public ReportTable<PromotionReportRow> promotionTable() {
		return promotionTable;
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

	public String programTitle() {
		return programTitle;
	}

	private void setProgramTitle(String text) {
		programTitle = text;
		programCard.setTitle(text);
	}

	@Override
	protected PromotionReportDto fetch(ReportFilter filter) {
		return api().promotionReport(filter.storeId(), filter.from(), filter.to());
	}

	@Override
	protected ReportHeader header(PromotionReportDto data) {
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
		promotionTable.clear();
		billChart.clear("");
		discountChart.clear("");
		chartNote.setText("");
		setProgramTitle("Các chương trình khuyến mãi");
	}

	@Override
	protected String emptyMessage(PromotionReportDto data) {
		return data.billsWithPromotion() + data.billsWithoutPromotion() == 0 ? "Không có hoá đơn nào trong kỳ này"
				: null;
	}

	@Override
	protected void render(PromotionReportDto data, ReportFilter filter) {
		List<BillGroup> groups = CampaignData.promotionGroups(data);
		BillGroup with = groups.get(0);
		double discount = CampaignData.promotionDiscount(data);
		withTile.show(Formats.number(with.bills()),
				with.billShare() == null ? "" : ReportFormat.percent(with.billShare()) + " số hoá đơn trong kỳ");
		discountTile.show(ReportFormat.money(discount),
				"Doanh số hoá đơn có khuyến mãi: " + ReportFormat.money(with.sales()));
		programTile.show(Formats.number(data.rows().size()), with.average() == null ? ""
				: "Trung bình hoá đơn có khuyến mãi: " + ReportFormat.money(with.average()));

		billTable.show(groups.subList(0, 2), groups.get(2), false);
		billChart.show(CampaignData.billPie(groups), "Chưa có hoá đơn trong kỳ");
		discountChart.show(CampaignData.promotionChart(data), "Không có chương trình nào giảm tiền trong kỳ");
		chartNote.setText(CampaignData.limitNote(
				(int) data.rows().stream().filter(row -> row.discountAmount() > 0).count(), "chương trình"));
		promotionTable.show(data.rows(), null, false);
		setProgramTitle("Các chương trình khuyến mãi: " + ReportFormat.number(data.rows().size())
				+ " chương trình  ·  tổng tiền giảm " + ReportFormat.money(discount));
	}

	@Override
	protected List<ReportExcel.SheetData> sheets(PromotionReportDto data, ReportFilter filter) {
		return List.of(new ReportExcel.SheetData("Khuyến mãi",
				List.of(billTable.toExcel("Hoá đơn có và không có khuyến mãi"),
						promotionTable.toExcel("Các chương trình khuyến mãi"))));
	}

	@Override
	protected List<String> filterLines(PromotionReportDto current, ReportFilter filter) {
		List<String> lines = new ArrayList<>(super.filterLines(current, filter));
		lines.add("Theo ngày thanh toán, chưa trừ hàng trả; chỉ có số liệu từ giai đoạn 6");
		return lines;
	}
}
