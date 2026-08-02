package ui;

import java.awt.BorderLayout;
import java.awt.GridLayout;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import javax.swing.BorderFactory;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTabbedPane;

import com.formdev.flatlaf.FlatClientProperties;
import com.omegabook.client.export.ReportExcel;
import com.omegabook.client.export.ReportExcel.Format;
import com.omegabook.client.report.HorizontalBarChart;
import com.omegabook.client.report.KpiTile;
import com.omegabook.client.report.ReportFilter;
import com.omegabook.client.report.ReportFormat;
import com.omegabook.client.report.ReportScreen;
import com.omegabook.client.report.ReportTable;
import com.omegabook.client.report.ReportTable.Column;
import com.omegabook.client.report.SummarySheet;
import com.omegabook.client.swing.Choice;
import com.omegabook.client.swing.Ui;
import com.omegabook.common.dto.report.CustomerFigures;
import com.omegabook.common.dto.report.CustomerReportDto;
import com.omegabook.common.dto.report.DemographicRow;
import com.omegabook.common.dto.report.RankRow;
import com.omegabook.common.dto.report.ReportHeader;
import com.omegabook.common.dto.report.TopCustomerRow;
import com.omegabook.common.enums.AgeGroup;
import com.omegabook.common.enums.CustomerRank;
import com.omegabook.common.enums.Gender;

/**
 * Thống kê khách hàng: ô số (tỉ lệ hoá đơn có khách thành viên, khách mua, khách mới, khách quay lại, tỉ lệ mua lại,
 * doanh thu / khách) có so sánh, khách mua theo hạng, theo giới tính và nhóm tuổi, và khách mua nhiều nhất (số điện
 * thoại đã che). Chỉ tính khách thành viên; khách lẻ không vào nhóm nào.
 */
public final class CustomerReport_GUI extends ReportScreen<CustomerReportDto> {

	private static final long serialVersionUID = 1L;
	private static final String UNKNOWN = "Không rõ";

	/** Một dòng theo hạng (hoặc dòng tổng). */
	private record RankLine(String label, int customers, int bills, double revenue, Double share) {

		Double averageBill() {
			return bills == 0 ? null : revenue / bills;
		}
	}

	/** Một nhóm giới tính × tuổi (hoặc dòng tổng). */
	private record GroupLine(String gender, String ageGroup, int customers, Double customerShare, double revenue) {

		Double revenuePerCustomer() {
			return customers == 0 ? null : revenue / customers;
		}

		String label() {
			return gender + " · " + ageGroup;
		}
	}

	private record TopLine(int no, TopCustomerRow row) {
	}

	private final KpiTile tile_memberShare = new KpiTile("Hoá đơn có khách thành viên", true);
	private final KpiTile tile_customers = new KpiTile("Khách thành viên mua hàng", true);
	private final KpiTile tile_new = new KpiTile("Khách mới", true);
	private final KpiTile tile_returning = new KpiTile("Khách quay lại", true);
	private final KpiTile tile_repeat = new KpiTile("Tỉ lệ mua lại trong kỳ", true);
	private final KpiTile tile_revenue = new KpiTile("Doanh thu thuần / khách", true);
	private final JComboBox<Choice<Boolean>> cmb_measure = new JComboBox<>();
	private final HorizontalBarChart demographicChart = new HorizontalBarChart();

	private final ReportTable<RankLine> rankTable = new ReportTable<RankLine>(false,
			Column.<RankLine>text("Hạng thành viên (hiện tại)", RankLine::label, 200),
			Column.<RankLine>integer("Số khách mua", RankLine::customers).withWidth(110),
			Column.<RankLine>integer("Số hoá đơn", RankLine::bills).withWidth(100),
			Column.<RankLine>money("Doanh thu thuần", RankLine::revenue).withWidth(140),
			Column.<RankLine>percent("Tỉ trọng doanh thu", RankLine::share).withWidth(130),
			Column.<RankLine>money("Trung bình / hoá đơn", RankLine::averageBill).withWidth(150));
	private final ReportTable<GroupLine> demographicTable = new ReportTable<GroupLine>(false,
			Column.<GroupLine>text("Giới tính", GroupLine::gender, 100),
			Column.<GroupLine>text("Nhóm tuổi", GroupLine::ageGroup, 160),
			Column.<GroupLine>integer("Số khách mua", GroupLine::customers).withWidth(110),
			Column.<GroupLine>percent("Tỉ lệ khách", GroupLine::customerShare).withWidth(100),
			Column.<GroupLine>money("Doanh thu thuần", GroupLine::revenue).withWidth(140),
			Column.<GroupLine>money("Doanh thu / khách", GroupLine::revenuePerCustomer).withWidth(140));
	private final ReportTable<TopLine> topTable = new ReportTable<TopLine>(false,
			Column.<TopLine>integer("STT", TopLine::no).withWidth(50),
			Column.<TopLine>text("Tên khách hàng", line -> line.row().name(), 220),
			Column.<TopLine>text("Số điện thoại", line -> line.row().maskedPhone(), 120),
			Column.<TopLine>text("Hạng", line -> line.row().rank(), 100),
			Column.<TopLine>integer("Số hoá đơn", line -> line.row().billCount()).withWidth(100),
			Column.<TopLine>money("Doanh thu thuần", line -> line.row().netRevenue()).withWidth(140),
			Column.<TopLine>dateTime("Lần mua gần nhất", line -> line.row().lastPurchaseAt()).withWidth(140));

	public CustomerReport_GUI() {
		super(true);
		JPanel tiles = new JPanel(new GridLayout(1, 0, 8, 0));
		for (KpiTile tile : tiles()) {
			tiles.add(tile);
		}

		cmb_measure.addItem(new Choice<>("Số khách mua", Boolean.FALSE));
		cmb_measure.addItem(new Choice<>("Doanh thu thuần", Boolean.TRUE));
		cmb_measure.addActionListener(e -> renderDemographics());
		JLabel demographicNote = new JLabel("Khách mua trong kỳ theo giới tính và tuổi tại ngày cuối kỳ;"
				+ " \"Không rõ\": khách chưa có ngày sinh.");
		demographicNote.putClientProperty(FlatClientProperties.STYLE, "foreground: $Label.disabledForeground");
		JPanel demographicTop = new JPanel(new BorderLayout(0, 2));
		demographicTop.add(Ui.row(new JLabel("Biểu đồ theo:"), cmb_measure), BorderLayout.NORTH);
		demographicTop.add(demographicNote, BorderLayout.SOUTH);
		JScrollPane chartScroll = new JScrollPane(demographicChart);
		chartScroll.setBorder(BorderFactory.createEmptyBorder(4, 4, 4, 4));
		JSplitPane demographicSplit = new JSplitPane(JSplitPane.VERTICAL_SPLIT, chartScroll,
				demographicTable.component());
		demographicSplit.setResizeWeight(0.5);
		demographicSplit.setDividerLocation(280);
		JPanel demographicPanel = new JPanel(new BorderLayout(0, 6));
		demographicPanel.add(demographicTop, BorderLayout.NORTH);
		demographicPanel.add(demographicSplit, BorderLayout.CENTER);

		JLabel topNote = new JLabel("Tối đa 20 khách có doanh thu thuần cao nhất trong kỳ; số điện thoại đã che"
				+ " bớt để bảo vệ dữ liệu cá nhân.");
		topNote.putClientProperty(FlatClientProperties.STYLE, "foreground: $Label.disabledForeground");
		JPanel topPanel = new JPanel(new BorderLayout(0, 4));
		topPanel.add(topNote, BorderLayout.NORTH);
		topPanel.add(topTable.component(), BorderLayout.CENTER);

		JTabbedPane tabs = new JTabbedPane();
		tabs.addTab("Theo hạng thành viên", rankTable.component());
		tabs.addTab("Theo giới tính, tuổi", demographicPanel);
		tabs.addTab("Khách mua nhiều nhất", topPanel);

		JLabel note = new JLabel("Chỉ tính khách thành viên (hoá đơn khách lẻ không gắn với khách nào). Khách mới: mua"
				+ " lần đầu trên toàn chuỗi trong kỳ; khách quay lại: đã mua trước kỳ. Doanh thu đã trừ hàng trả.");
		note.putClientProperty(FlatClientProperties.STYLE, "foreground: $Label.disabledForeground");
		JPanel north = new JPanel(new BorderLayout(0, 4));
		north.add(tiles, BorderLayout.CENTER);
		north.add(note, BorderLayout.SOUTH);

		JPanel content = new JPanel(new BorderLayout(0, 6));
		content.add(north, BorderLayout.NORTH);
		content.add(tabs, BorderLayout.CENTER);
		start(content);
	}

	private List<KpiTile> tiles() {
		return List.of(tile_memberShare, tile_customers, tile_new, tile_returning, tile_repeat, tile_revenue);
	}

	@Override
	protected String reportTitle() {
		return "Thống kê khách hàng";
	}

	@Override
	protected String fileName() {
		return "ThongKeKhachHang";
	}

	@Override
	protected CustomerReportDto fetch(ReportFilter filter) {
		return api.customerReport(filter.storeId(), filter.from(), filter.to(), filter.compare());
	}

	@Override
	protected ReportHeader header(CustomerReportDto data) {
		return data.header();
	}

	@Override
	protected void clearContent() {
		tiles().forEach(KpiTile::clear);
		rankTable.clear();
		demographicTable.clear();
		demographicChart.setBars(List.of());
		topTable.clear();
	}

	@Override
	protected void render(CustomerReportDto data, ReportFilter filter) {
		CustomerFigures now = data.totals();
		CustomerFigures before = data.compareTotals();
		boolean comparing = before != null;

		Double revenueShare = ReportFormat.share(now.memberNetRevenue(), now.netRevenue());
		tile_memberShare.show(ReportFormat.percent(now.memberBillShare()),
				ReportFormat.number(now.memberBillCount()) + " / " + ReportFormat.number(now.billCount())
						+ " hoá đơn" + (revenueShare == null ? ""
								: "  ·  " + ReportFormat.percent(revenueShare) + " doanh thu"));
		tile_memberShare.compareRate(now.memberBillShare(), comparing ? before.memberBillShare() : null);

		tile_customers.show(ReportFormat.number(now.customers()), "Khách thành viên có hoá đơn trong kỳ");
		tile_customers.compareCount(now.customers(), comparing ? (long) before.customers() : null);

		tile_new.show(ReportFormat.number(now.newCustomers()),
				shareText(now.newCustomers(), now.customers()) + "Mua lần đầu");
		tile_new.compareCount(now.newCustomers(), comparing ? (long) before.newCustomers() : null);

		tile_returning.show(ReportFormat.number(now.returningCustomers()),
				shareText(now.returningCustomers(), now.customers()) + "Đã mua trước kỳ");
		tile_returning.compareCount(now.returningCustomers(), comparing ? (long) before.returningCustomers() : null);

		tile_repeat.show(ReportFormat.percent(now.repeatRate()),
				ReportFormat.number(now.repeatCustomers()) + " khách mua từ 2 hoá đơn");
		tile_repeat.compareRate(now.repeatRate(), comparing ? before.repeatRate() : null);

		tile_revenue.show(ReportFormat.money(now.revenuePerCustomer()),
				"Khách thành viên: " + ReportFormat.money(now.memberNetRevenue()));
		tile_revenue.compareMoney(now.revenuePerCustomer(), comparing ? before.revenuePerCustomer() : null);

		renderRanks(data.byRank() == null ? List.of() : data.byRank());
		renderDemographics(data);
		List<TopCustomerRow> top = data.topCustomers() == null ? List.of() : data.topCustomers();
		List<TopLine> topLines = new ArrayList<>();
		for (int i = 0; i < top.size(); i++) {
			topLines.add(new TopLine(i + 1, top.get(i)));
		}
		topTable.show(topLines, null, false);
	}

	private static String shareText(int part, int whole) {
		Double share = ReportFormat.share(part, whole);
		return share == null ? "" : ReportFormat.percent(share) + " khách mua  ·  ";
	}

	private void renderRanks(List<RankRow> rows) {
		int customers = 0;
		int bills = 0;
		double revenue = 0;
		for (RankRow row : rows) {
			customers += row.customers();
			bills += row.billCount();
			revenue += row.netRevenue();
		}
		double total = revenue;
		List<RankLine> lines = new ArrayList<>();
		// Theo thứ tự hạng (không hạng, bạc, vàng, kim cương), không theo thứ tự server trả về
		for (CustomerRank rank : CustomerRank.values()) {
			for (RankRow row : rows) {
				if (row.rank() == rank) {
					lines.add(rankLine(rankName(rank), row, total));
				}
			}
		}
		for (RankRow row : rows) {
			if (row.rank() == null) {
				lines.add(rankLine(UNKNOWN, row, total));
			}
		}
		rankTable.show(lines, rows.isEmpty() ? null
				: new RankLine("Tổng", customers, bills, revenue, total == 0 ? null : 100.0), false);
	}

	private static RankLine rankLine(String label, RankRow row, double total) {
		return new RankLine(label, row.customers(), row.billCount(), row.netRevenue(),
				ReportFormat.share(row.netRevenue(), total));
	}

	private static String rankName(CustomerRank rank) {
		return rank == CustomerRank.NOTHING ? "Chưa có hạng" : Ui.label(rank);
	}

	// ---------------------------------------------------------------- giới tính, tuổi

	private void renderDemographics() {
		CustomerReportDto current = data();
		if (current != null) {
			renderDemographics(current);
		}
	}

	/** Đủ mọi nhóm giới tính × tuổi (kể cả nhóm không có khách), theo thứ tự tự nhiên; thêm nhóm "Không rõ". */
	private void renderDemographics(CustomerReportDto data) {
		List<DemographicRow> rows = data.byDemographic() == null ? List.of() : data.byDemographic();
		List<Gender> genders = new ArrayList<>(Arrays.asList(Gender.values()));
		if (rows.stream().anyMatch(row -> row.gender() == null)) {
			genders.add(null);
		}
		List<AgeGroup> ages = new ArrayList<>(Arrays.asList(AgeGroup.values()));
		ages.add(null);
		int customers = rows.stream().mapToInt(DemographicRow::customers).sum();
		double revenue = rows.stream().mapToDouble(DemographicRow::netRevenue).sum();

		Map<String, GroupLine> lines = new LinkedHashMap<>();
		for (Gender gender : genders) {
			for (AgeGroup age : ages) {
				int count = 0;
				double amount = 0;
				for (DemographicRow row : rows) {
					if (row.gender() == gender && Objects.equals(row.ageGroup(), age)) {
						count += row.customers();
						amount += row.netRevenue();
					}
				}
				String genderName = gender == null ? UNKNOWN : Ui.label(gender);
				String ageName = age == null ? UNKNOWN : Ui.label(age);
				lines.put(genderName + "|" + ageName, new GroupLine(genderName, ageName, count,
						ReportFormat.share(count, customers), amount));
			}
		}
		List<GroupLine> list = new ArrayList<>(lines.values());
		demographicTable.show(list, rows.isEmpty() ? null
				: new GroupLine("Tổng", "", customers, customers == 0 ? null : 100.0, revenue), false);

		boolean byRevenue = Boolean.TRUE.equals(Choice.selected(cmb_measure));
		demographicChart.setEmptyText("Không có khách thành viên mua hàng trong kỳ");
		demographicChart.setBars(rows.isEmpty() ? List.of() : list.stream().map(line -> {
			double value = byRevenue ? line.revenue() : line.customers();
			String text = byRevenue ? ReportFormat.money(line.revenue())
					: ReportFormat.number(line.customers()) + " khách";
			return new HorizontalBarChart.Bar(line.label(), value, text, line.label() + ": "
					+ ReportFormat.number(line.customers()) + " khách, " + ReportFormat.money(line.revenue()));
		}).toList());
	}

	// ---------------------------------------------------------------- Excel

	@Override
	protected List<ReportExcel.SheetData> sheets(CustomerReportDto data, ReportFilter filter) {
		CustomerFigures now = data.totals();
		CustomerFigures before = data.compareTotals();
		boolean comparing = before != null;
		SummarySheet summary = new SummarySheet(comparing)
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
						comparing ? before.revenuePerCustomer() : null, Format.MONEY);
		return List.of(summary.sheet(),
				new ReportExcel.SheetData("Theo hạng", List.of(rankTable.toExcel("Theo hạng thành viên hiện tại"))),
				new ReportExcel.SheetData("Theo giới tính, tuổi",
						List.of(demographicTable.toExcel("Theo giới tính, nhóm tuổi (tuổi tại ngày cuối kỳ)"))),
				new ReportExcel.SheetData("Khách mua nhiều nhất",
						List.of(topTable.toExcel("Khách mua nhiều nhất (số điện thoại đã che)"))));
	}
}
