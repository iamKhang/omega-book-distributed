package ui;

import java.awt.BorderLayout;
import java.util.ArrayList;
import java.util.List;

import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTabbedPane;

import com.formdev.flatlaf.FlatClientProperties;
import com.omegabook.client.export.ReportExcel;
import com.omegabook.client.report.ReportFilter;
import com.omegabook.client.report.ReportFormat;
import com.omegabook.client.report.ReportScreen;
import com.omegabook.client.report.ReportTable;
import com.omegabook.client.report.ReportTable.Column;
import com.omegabook.common.dto.report.CashierRow;
import com.omegabook.common.dto.report.EmployeeReportDto;
import com.omegabook.common.dto.report.ReportHeader;
import com.omegabook.common.dto.report.SellerRow;

/**
 * Thống kê nhân viên: số liệu bán hàng theo người bán (sắp theo tên, không xếp hạng) và ca thu ngân (chỉ khi có quyền
 * xem quỹ tiền mặt).
 */
public final class EmployeeReport_GUI extends ReportScreen<EmployeeReportDto> {

	private static final long serialVersionUID = 1L;

	private final JTabbedPane tabs = new JTabbedPane();
	private final JPanel cashierTab = new JPanel(new BorderLayout(0, 4));
	private final JLabel lbl_sellerTotals = new JLabel(" ");

	private final ReportTable<SellerRow> sellerTable = new ReportTable<SellerRow>(true,
			Column.<SellerRow>text("Mã nhân viên", SellerRow::employeeId, 110),
			Column.<SellerRow>text("Nhân viên", SellerRow::name, 200),
			Column.<SellerRow>text("Cửa hàng", SellerRow::storeName, 160),
			Column.<SellerRow>integer("Số ngày có bán", SellerRow::activeDays).withWidth(110),
			Column.<SellerRow>integer("Số hoá đơn", SellerRow::billCount).withWidth(100),
			Column.<SellerRow>money("Doanh số bán (gồm VAT)", SellerRow::salesAmount).withWidth(160),
			Column.<SellerRow>money("Trung bình / hoá đơn", SellerRow::averageBill).withWidth(150),
			Column.<SellerRow>decimal("SL / hoá đơn", SellerRow::averageQuantity).withWidth(100),
			Column.<SellerRow>money("Giảm giá đã cho", SellerRow::discountAmount).withWidth(140),
			Column.<SellerRow>money("Hàng trả (gồm VAT)", SellerRow::returnAmount).withWidth(140),
			Column.<SellerRow>money("Doanh thu thuần", SellerRow::netRevenue).withWidth(140),
			Column.<SellerRow>money("Lợi nhuận gộp", SellerRow::grossProfit).withWidth(140).profitOnly());
	private final ReportTable<CashierRow> cashierTable = new ReportTable<CashierRow>(true,
			Column.<CashierRow>text("Mã nhân viên", CashierRow::employeeId, 110),
			Column.<CashierRow>text("Nhân viên", CashierRow::name, 200),
			Column.<CashierRow>text("Cửa hàng", CashierRow::storeName, 160),
			Column.<CashierRow>integer("Số ca đã mở", CashierRow::sessions).withWidth(100),
			Column.<CashierRow>integer("Số ca đã kết", CashierRow::closedSessions).withWidth(100),
			Column.<CashierRow>money("Tổng tiền thừa", CashierRow::overage).withWidth(140),
			Column.<CashierRow>money("Tổng tiền thiếu", CashierRow::shortage).withWidth(140),
			Column.<CashierRow>integer("Số ca lệch quá ngưỡng", CashierRow::overThreshold).withWidth(150));

	public EmployeeReport_GUI() {
		super(false);
		JLabel sellerNote = note("Sắp theo tên, không xếp hạng: đọc kèm số ngày có bán và cửa hàng. Hàng trả, đổi"
				+ " hàng tính cho người bán hoá đơn gốc, vào ngày duyệt; doanh thu thuần chưa gồm VAT.");
		JPanel sellerTab = new JPanel(new BorderLayout(0, 4));
		sellerTab.add(sellerNote, BorderLayout.NORTH);
		sellerTab.add(sellerTable.component(), BorderLayout.CENTER);
		sellerTab.add(lbl_sellerTotals, BorderLayout.SOUTH);

		cashierTab.add(note("Ca thu ngân theo ngày làm việc của ca; tiền thiếu ghi số dương. Ngưỡng lệch là ngưỡng"
				+ " của từng cửa hàng."), BorderLayout.NORTH);
		cashierTab.add(cashierTable.component(), BorderLayout.CENTER);

		tabs.addTab("Người bán", sellerTab);
		start(tabs);
	}

	private static JLabel note(String text) {
		JLabel label = new JLabel(text);
		label.putClientProperty(FlatClientProperties.STYLE, "foreground: $Label.disabledForeground");
		return label;
	}

	@Override
	protected String reportTitle() {
		return "Thống kê nhân viên";
	}

	@Override
	protected String fileName() {
		return "ThongKeNhanVien";
	}

	@Override
	protected EmployeeReportDto fetch(ReportFilter filter) {
		return api.employeeReport(filter.storeId(), filter.from(), filter.to());
	}

	@Override
	protected ReportHeader header(EmployeeReportDto data) {
		return data.header();
	}

	@Override
	protected void clearContent() {
		sellerTable.clear();
		cashierTable.clear();
		lbl_sellerTotals.setText(" ");
		tabs.remove(cashierTab);
	}

	@Override
	protected void render(EmployeeReportDto data, ReportFilter filter) {
		boolean profit = data.header().profitVisible();
		List<SellerRow> sellers = data.sellers() == null ? List.of() : data.sellers();
		sellerTable.show(sellers, null, profit);
		lbl_sellerTotals.setText(sellerTotals(sellers, profit));
		if (data.cashiers() != null) {
			cashierTable.show(data.cashiers(), null, false);
			if (tabs.indexOfComponent(cashierTab) < 0) {
				tabs.addTab("Ca thu ngân", cashierTab);
			}
		} else {
			cashierTable.clear();
			tabs.remove(cashierTab);
		}
	}

	private static String sellerTotals(List<SellerRow> sellers, boolean profit) {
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
		lines.add(lbl_sellerTotals.getText().trim());
		if (current.cashiers() == null) {
			lines.add("Không có số liệu ca thu ngân (cần quyền xem quỹ tiền mặt)");
		}
		return lines;
	}
}
