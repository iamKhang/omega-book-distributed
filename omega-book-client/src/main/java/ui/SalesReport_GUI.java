package ui;

import java.awt.BorderLayout;
import java.awt.GridLayout;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

import javax.swing.BorderFactory;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JSplitPane;
import javax.swing.JTabbedPane;

import com.formdev.flatlaf.FlatClientProperties;
import com.omegabook.client.export.ReportExcel;
import com.omegabook.client.export.ReportExcel.Format;
import com.omegabook.client.report.CategoryBarChart;
import com.omegabook.client.report.KpiTile;
import com.omegabook.client.report.ReportFilter;
import com.omegabook.client.report.ReportFormat;
import com.omegabook.client.report.ReportPeriod;
import com.omegabook.client.report.ReportScreen;
import com.omegabook.client.report.ReportTable;
import com.omegabook.client.report.ReportTable.Column;
import com.omegabook.client.report.SummarySheet;
import com.omegabook.client.swing.Ui;
import com.omegabook.common.dto.report.PaymentSummary;
import com.omegabook.common.dto.report.ReportHeader;
import com.omegabook.common.dto.report.SalesFigures;
import com.omegabook.common.dto.report.SalesPoint;
import com.omegabook.common.dto.report.SalesReportDto;
import com.omegabook.common.dto.report.StoreSales;
import com.omegabook.common.dto.report.VatRateLine;
import com.omegabook.common.enums.ReportGrouping;

/**
 * Thống kê doanh thu: ô số chính kèm so sánh, biểu đồ doanh thu thuần theo ngày/tuần/tháng, bảng theo thời gian với đủ
 * chuỗi tiền hàng → giảm giá → hàng trả → VAT → doanh thu thuần → lợi nhuận gộp, bảng theo cửa hàng, theo thuế suất và
 * phần thanh toán. Bấm vào cột biểu đồ hoặc bấm đúp một dòng để xem các chứng từ của khoảng ngày đó.
 */
public final class SalesReport_GUI extends ReportScreen<SalesReportDto> {

	private static final long serialVersionUID = 1L;
	private static final DateTimeFormatter DAY_MONTH = DateTimeFormatter.ofPattern("dd/MM");
	private static final DateTimeFormatter DAY_MONTH_YEAR = DateTimeFormatter.ofPattern("dd/MM/yy");
	private static final DateTimeFormatter MONTH_YEAR = DateTimeFormatter.ofPattern("MM/yyyy");

	/**
	 * Một dòng của bảng theo thời gian hoặc theo cửa hàng.
	 *
	 * @param point   khoảng ngày (dòng theo thời gian), {@code null} với dòng cửa hàng, dòng tổng
	 * @param compare số liệu của nhóm tương ứng trong kỳ so sánh, {@code null} nếu không có
	 */
	private record Line(String label, SalesPoint point, SalesFigures figures, String compareLabel,
			SalesFigures compare) {
	}

	private record VatLine(String label, double netSalesAmount, double netRevenue, double vat) {
	}

	private record PaymentLine(String label, Integer count, Double amount) {
	}

	private final JComboBox<ReportGrouping> cmb_grouping = Ui.enumCombo(false, ReportGrouping.values());
	private final KpiTile tile_revenue = new KpiTile("Doanh thu thuần (chưa VAT)", true);
	private final KpiTile tile_bills = new KpiTile("Số hoá đơn", true);
	private final KpiTile tile_average = new KpiTile("Trung bình / hoá đơn", true);
	private final KpiTile tile_quantity = new KpiTile("Số lượng / hoá đơn", true);
	private final KpiTile tile_returns = new KpiTile("Hàng bán bị trả lại", false);
	private final KpiTile tile_profit = new KpiTile("Lợi nhuận gộp", true);
	private final JPanel pnl_tiles = new JPanel(new GridLayout(1, 0, 8, 0));
	private final JLabel lbl_warning = new JLabel();
	private final JLabel lbl_chartTitle = Ui.bold(" ");
	private final CategoryBarChart chart = new CategoryBarChart();
	private final JTabbedPane tabs = new JTabbedPane();
	private final JComponent storeTab;

	private final ReportTable<Line> periodTable = new ReportTable<>(false, figureColumns("Thời gian", true));
	private final ReportTable<Line> storeTable = new ReportTable<>(false, figureColumns("Cửa hàng", false));
	private final ReportTable<VatLine> vatTable = new ReportTable<>(false,
			Column.<VatLine>text("Thuế suất", VatLine::label, 160),
			Column.<VatLine>money("Doanh số thuần (gồm VAT)", VatLine::netSalesAmount).withWidth(170),
			Column.<VatLine>money("Doanh thu chưa thuế", VatLine::netRevenue).withWidth(160),
			Column.<VatLine>money("Tiền thuế GTGT", VatLine::vat).withWidth(140));
	private final ReportTable<PaymentLine> paymentTable = new ReportTable<>(false,
			Column.<PaymentLine>text("Khoản", PaymentLine::label, 420),
			Column.<PaymentLine>integer("Số chứng từ", PaymentLine::count).withWidth(110),
			Column.<PaymentLine>money("Số tiền (gồm VAT)", PaymentLine::amount).withWidth(160));

	/** Khoảng ngày lần gần nhất tự chọn cách nhóm (đổi kỳ thì chọn lại cách nhóm hợp với độ dài kỳ). */
	private ReportPeriod.Range groupedRange;
	private boolean adjustingGrouping;

	public SalesReport_GUI() {
		super(true);
		filterBar.addExtras(new JLabel("Nhóm theo:"), cmb_grouping);
		cmb_grouping.addActionListener(e -> {
			if (!adjustingGrouping) {
				reload();
			}
		});
		chart.onBarClicked(this::openPoint);
		periodTable.onDoubleClick(line -> {
			if (line.point() != null) {
				openDocuments(line.point().from(), line.point().to());
			}
		});

		for (KpiTile tile : List.of(tile_revenue, tile_bills, tile_average, tile_quantity, tile_returns,
				tile_profit)) {
			pnl_tiles.add(tile);
		}
		lbl_warning.putClientProperty(FlatClientProperties.STYLE, "foreground: $Actions.Red");
		lbl_warning.setVisible(false);
		JPanel north = new JPanel(new BorderLayout(0, 4));
		north.add(pnl_tiles, BorderLayout.CENTER);
		north.add(lbl_warning, BorderLayout.SOUTH);

		JPanel chartPanel = new JPanel(new BorderLayout(0, 4));
		chartPanel.add(lbl_chartTitle, BorderLayout.NORTH);
		chartPanel.add(chart, BorderLayout.CENTER);
		chartPanel.setBorder(BorderFactory.createEmptyBorder(4, 4, 4, 4));
		JSplitPane overview = new JSplitPane(JSplitPane.VERTICAL_SPLIT, chartPanel, periodTable.component());
		overview.setResizeWeight(0.55);
		overview.setDividerLocation(330);
		storeTab = storeTable.component();
		tabs.addTab("Theo thời gian", overview);
		tabs.addTab("Thuế GTGT", vatTable.component());
		tabs.addTab("Thanh toán", paymentTable.component());

		JPanel content = new JPanel(new BorderLayout(0, 6));
		content.add(north, BorderLayout.NORTH);
		content.add(tabs, BorderLayout.CENTER);
		start(content);
	}

	/** Các cột của chuỗi số liệu (mục 3.1 tài liệu thống kê). */
	@SuppressWarnings("unchecked")
	private static Column<Line>[] figureColumns(String labelName, boolean withCompare) {
		List<Column<Line>> columns = new ArrayList<>();
		columns.add(Column.text(labelName, Line::label, 170));
		columns.add(Column.integer("Số hoá đơn", line -> line.figures().billCount()));
		columns.add(Column.money("Tiền hàng", line -> line.figures().grossAmount()));
		columns.add(Column.money("Giảm giá sản phẩm", line -> line.figures().productDiscount()));
		columns.add(Column.money("Giảm giá hoá đơn", line -> line.figures().orderDiscount()));
		columns.add(Column.money("Giảm voucher", line -> line.figures().voucherDiscount()));
		columns.add(Column.money("Doanh số bán", line -> line.figures().salesAmount()));
		columns.add(Column.money("Hàng trả", line -> line.figures().returnAmount()));
		columns.add(Column.money("Hàng giao khi đổi", line -> line.figures().exchangeAmount()));
		columns.add(Column.money("Doanh số thuần", line -> line.figures().netSalesAmount()));
		columns.add(Column.money("Thuế GTGT", line -> line.figures().vat()));
		columns.add(Column.money("Doanh thu thuần", line -> line.figures().netRevenue()));
		columns.add(Column.<Line>money("Giá vốn", line -> line.figures().cost()).profitOnly());
		columns.add(Column.<Line>money("Lợi nhuận gộp", line -> line.figures().grossProfit()).profitOnly());
		columns.add(Column.<Line>percent("% lợi nhuận gộp", line -> line.figures().grossMargin()).profitOnly());
		columns.add(Column.<Line>money("Doanh thu chưa có giá vốn", line -> line.figures().uncostedRevenue())
				.withWidth(170).profitOnly());
		if (withCompare) {
			columns.add(Column.<Line>text("Kỳ so sánh", Line::compareLabel, 170).compareOnly()
					.whenEmpty("Không có ngày tương ứng"));
			columns.add(Column.<Line>money("Doanh thu thuần kỳ so sánh",
					line -> line.compare() == null ? null : line.compare().netRevenue()).withWidth(170).compareOnly());
			columns.add(Column.<Line>percent("Thay đổi doanh thu thuần", line -> line.compare() == null ? null
					: ReportFormat.change(line.figures().netRevenue(), line.compare().netRevenue())).withWidth(150)
					.compareOnly());
		}
		return columns.toArray(Column[]::new);
	}

	@Override
	protected String reportTitle() {
		return "Thống kê doanh thu";
	}

	@Override
	protected String fileName() {
		return "ThongKeDoanhThu";
	}

	/** Đổi kỳ thì chọn lại cách nhóm hợp với độ dài kỳ (người dùng vẫn đổi được sau đó). */
	@Override
	protected void reload() {
		ReportPeriod.Range range = filterBar.range();
		if (range != null && !range.equals(groupedRange)) {
			groupedRange = range;
			adjustingGrouping = true;
			try {
				cmb_grouping.setSelectedItem(range.suggestedGrouping());
			} finally {
				adjustingGrouping = false;
			}
		}
		super.reload();
	}

	@Override
	protected SalesReportDto fetch(ReportFilter filter) {
		ReportGrouping grouping = Ui.selected(cmb_grouping);
		return api.salesReport(filter.storeId(), filter.from(), filter.to(), filter.compare(),
				grouping == null ? ReportGrouping.DAY : grouping);
	}

	@Override
	protected ReportHeader header(SalesReportDto data) {
		return data.header();
	}

	@Override
	protected void clearContent() {
		for (KpiTile tile : List.of(tile_revenue, tile_bills, tile_average, tile_quantity, tile_returns,
				tile_profit)) {
			tile.clear();
		}
		lbl_warning.setVisible(false);
		lbl_chartTitle.setText(" ");
		chart.clear("");
		periodTable.clear();
		storeTable.clear();
		vatTable.clear();
		paymentTable.clear();
		tabs.remove(storeTab);
	}

	@Override
	protected void render(SalesReportDto data, ReportFilter filter) {
		boolean profit = data.header().profitVisible();
		boolean comparing = data.compareTotals() != null;
		renderTiles(data.totals(), data.compareTotals(), profit);

		SalesFigures totals = data.totals();
		lbl_warning.setVisible(profit && ReportFormat.nonZero(totals.uncostedRevenue()));
		lbl_warning.setText("Doanh thu chưa có giá vốn: " + ReportFormat.money(totals.uncostedRevenue())
				+ " (hoá đơn trước khi có thẻ kho, sản phẩm chưa từng nhập): không tính vào giá vốn, lợi nhuận gộp"
				+ " và tỉ suất lợi nhuận");

		List<SalesPoint> series = data.series();
		List<SalesPoint> compareSeries = data.compareSeries() == null ? List.of() : data.compareSeries();
		boolean sameYear = series.isEmpty() || series.get(0).from().getYear() == series.get(series.size() - 1)
				.to().getYear();
		List<String> categories = new ArrayList<>();
		List<Double> values = new ArrayList<>();
		List<Double> compareValues = new ArrayList<>();
		List<Line> lines = new ArrayList<>();
		for (int i = 0; i < series.size(); i++) {
			SalesPoint point = series.get(i);
			SalesPoint other = i < compareSeries.size() ? compareSeries.get(i) : null;
			categories.add(chartLabel(data.grouping(), point, sameYear));
			values.add(point.figures().netRevenue());
			compareValues.add(other == null ? 0 : other.figures().netRevenue());
			lines.add(new Line(tableLabel(data.grouping(), point), point, point.figures(),
					other == null ? null : ReportFormat.range(other.from(), other.to()),
					other == null ? null : other.figures()));
		}
		String groupingName = Ui.label(data.grouping()).toLowerCase();
		lbl_chartTitle.setText("Doanh thu thuần theo " + groupingName + " (bấm vào cột để xem các chứng từ)");
		chart.show(categories, "Kỳ này", values, comparing ? filter.compare().displayName() : null,
				compareValues);
		periodTable.show(lines,
				new Line("Tổng", null, totals,
						comparing ? ReportFormat.range(data.header().compareFrom(), data.header().compareTo()) : null,
						data.compareTotals()),
				profit, comparing);

		List<StoreSales> stores = data.byStore() == null ? List.of() : data.byStore();
		if (stores.size() > 1) {
			storeTable.show(stores.stream()
					.map(store -> new Line(store.storeName() == null ? "Không rõ cửa hàng" : store.storeName(), null,
							store.figures(), null, null))
					.toList(), new Line("Tổng", null, totals, null, null), profit);
			if (tabs.indexOfComponent(storeTab) < 0) {
				tabs.insertTab("Theo cửa hàng", null, storeTab, null, 1);
			}
		} else {
			storeTable.clear();
			tabs.remove(storeTab);
		}

		List<VatLine> vat = new ArrayList<>();
		for (VatRateLine line : data.byVatRate() == null ? List.<VatRateLine>of() : data.byVatRate()) {
			vat.add(new VatLine(vatRateLabel(line.rate()), line.netSalesAmount(), line.netRevenue(), line.vat()));
		}
		vatTable.show(vat, new VatLine("Tổng", totals.netSalesAmount(), totals.netRevenue(), totals.vat()), false);

		PaymentSummary payments = data.payments();
		paymentTable.show(payments == null ? List.of() : List.of(
				new PaymentLine("Hoá đơn thanh toán tiền mặt", payments.cashBills(), payments.cashSales()),
				new PaymentLine("Hoá đơn thanh toán ATM", payments.atmBills(), payments.atmSales()),
				new PaymentLine("Hoá đơn chuyển khoản PayOS", payments.payosBills(), payments.payosSales()),
				new PaymentLine("Hoá đơn ví MoMo", payments.momoBills(), payments.momoSales()),
				new PaymentLine("Khách trả thêm khi đổi hàng bằng tiền mặt", null, payments.exchangeCash()),
				new PaymentLine("Khách trả thêm khi đổi hàng bằng ATM", null, payments.exchangeAtm()),
				new PaymentLine("Hoàn tiền đã chuyển khoản cho khách trong kỳ", null, payments.refundsTransferred()),
				new PaymentLine("Hoàn tiền qua ví MoMo trong kỳ", null, payments.refundsGateway()),
				new PaymentLine("Đơn đổi trả đang chờ duyệt (hiện tại, chưa tính vào doanh thu)",
						payments.pendingReturns(), null)),
				null, false);
	}

	/** {@code null}: chứng từ cũ thiếu dòng hoặc thuế suất (cả số tiền tính vào doanh thu, thuế 0). */
	private static String vatRateLabel(Double rate) {
		if (rate == null) {
			return "Không rõ thuế suất";
		}
		return rate == 0 ? "Không chịu thuế" : ReportFormat.decimal(rate, 1) + "%";
	}

	private void renderTiles(SalesFigures totals, SalesFigures previous, boolean profit) {
		tile_revenue.show(ReportFormat.money(totals.netRevenue()),
				"Gồm VAT: " + ReportFormat.money(totals.netSalesAmount()));
		tile_revenue.compareMoney(totals.netRevenue(), previous == null ? null : previous.netRevenue());

		tile_bills.show(ReportFormat.number(totals.billCount()),
				ReportFormat.number(totals.returnCount()) + " đơn đổi trả đã duyệt");
		tile_bills.compareCount(totals.billCount(), previous == null ? null : (long) previous.billCount());

		tile_average.show(ReportFormat.money(totals.averageBill()), "Doanh số bán gồm VAT");
		tile_average.compareMoney(totals.averageBill(), previous == null ? null : previous.averageBill());

		tile_quantity.show(ReportFormat.decimal(totals.averageQuantity(), 2),
				"Tổng: " + ReportFormat.number(totals.quantitySold()) + " sản phẩm");
		tile_quantity.compare(previous == null ? null : ReportFormat.decimal(previous.averageQuantity(), 2),
				previous == null ? null : ReportFormat.change(totals.averageQuantity(), previous.averageQuantity()));

		Double returnShare = ReportFormat.share(totals.returnAmount(), totals.salesAmount());
		tile_returns.show(ReportFormat.money(totals.returnAmount()),
				returnShare == null ? "" : ReportFormat.percent(returnShare) + " doanh số bán");
		tile_returns.compareMoney(totals.returnAmount(), previous == null ? null : previous.returnAmount());

		if (profit && totals.grossProfit() != null) {
			Double margin = totals.grossMargin();
			tile_profit.show(ReportFormat.money(totals.grossProfit()),
					margin == null ? "" : "Tỉ suất " + ReportFormat.percent(margin));
			tile_profit.compareMoney(totals.grossProfit(), previous == null ? null : previous.grossProfit());
		} else {
			tile_profit.clear();
		}
		if (profit != (tile_profit.getParent() == pnl_tiles)) {
			if (profit) {
				pnl_tiles.add(tile_profit);
			} else {
				pnl_tiles.remove(tile_profit);
			}
			pnl_tiles.revalidate();
			pnl_tiles.repaint();
		}
	}

	private static String chartLabel(ReportGrouping grouping, SalesPoint point, boolean sameYear) {
		return switch (grouping) {
		case MONTH -> MONTH_YEAR.format(point.from());
		case DAY, WEEK -> (sameYear ? DAY_MONTH : DAY_MONTH_YEAR).format(point.from());
		};
	}

	private static String tableLabel(ReportGrouping grouping, SalesPoint point) {
		return switch (grouping) {
		case DAY -> Ui.format(point.from());
		case WEEK -> ReportFormat.range(point.from(), point.to());
		case MONTH -> "Tháng " + MONTH_YEAR.format(point.from())
				+ (point.from().getDayOfMonth() != 1 || point.to().plusDays(1).getDayOfMonth() != 1
						? " (" + ReportFormat.range(point.from(), point.to()) + ")"
						: "");
		};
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
			ReportDocumentsDialog.show(this, filter.storeId(), from, to);
		}
	}

	// ---------------------------------------------------------------- Excel

	@Override
	protected List<ReportExcel.SheetData> sheets(SalesReportDto data, ReportFilter filter) {
		List<ReportExcel.SheetData> sheets = new ArrayList<>();
		sheets.add(summary(data));
		sheets.add(new ReportExcel.SheetData("Theo thời gian",
				List.of(periodTable.toExcel("Theo " + Ui.label(data.grouping()).toLowerCase()))));
		if (tabs.indexOfComponent(storeTab) >= 0) {
			sheets.add(new ReportExcel.SheetData("Theo cửa hàng", List.of(storeTable.toExcel(null))));
		}
		sheets.add(new ReportExcel.SheetData("Thuế GTGT", List.of(vatTable.toExcel(null))));
		sheets.add(new ReportExcel.SheetData("Thanh toán", List.of(paymentTable.toExcel(null))));
		return sheets;
	}

	/** Bảng chỉ tiêu: kỳ này, kỳ so sánh và % thay đổi (khi có so sánh). */
	private static ReportExcel.SheetData summary(SalesReportDto data) {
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
