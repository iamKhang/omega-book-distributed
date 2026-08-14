package ui;

import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.GridLayout;
import java.util.ArrayList;
import java.util.List;

import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JSplitPane;
import javax.swing.SortOrder;

import com.formdev.flatlaf.FlatClientProperties;
import com.omegabook.client.export.ReportExcel;
import com.omegabook.client.report.ReportFilter;
import com.omegabook.client.report.ReportFormat;
import com.omegabook.client.report.ReportScreen;
import com.omegabook.client.report.ReportTable;
import com.omegabook.client.report.ReportTable.Column;
import com.omegabook.client.swing.Ui;
import com.omegabook.common.dto.report.ReportHeader;
import com.omegabook.common.dto.report.VoucherReportDto;
import com.omegabook.common.dto.report.VoucherReportRow;
import com.omegabook.common.dto.report.VoucherVatLine;

/**
 * Thống kê voucher: số mã tạo, phát hành, dùng, hết hạn, huỷ của từng đợt trong kỳ, tiền giảm, doanh số hoá đơn có
 * mã, so sánh hoá đơn có và không có mã, tiền voucher đã giảm theo thuế suất.
 */
public final class VoucherReport_GUI extends ReportScreen<VoucherReportDto> {

	private static final long serialVersionUID = 1L;

	/** Một dòng so sánh hoá đơn có / không có mã voucher. */
	private record BillGroup(String label, int bills, Double billShare, double sales) {

		Double average() {
			return bills == 0 ? null : sales / bills;
		}
	}

	/** Một dòng tiền giảm theo thuế suất (hoặc dòng tổng). */
	private record VatRow(String label, double amount) {
	}

	private final JLabel lbl_summary = Ui.bold(" ");
	private final ReportTable<BillGroup> billTable = new ReportTable<BillGroup>(false,
			Column.<BillGroup>text("Hoá đơn", BillGroup::label, 220),
			Column.<BillGroup>integer("Số hoá đơn", BillGroup::bills).withWidth(100),
			Column.<BillGroup>percent("Tỉ lệ hoá đơn", BillGroup::billShare).withWidth(110),
			Column.<BillGroup>money("Doanh số (gồm VAT)", BillGroup::sales).withWidth(150),
			Column.<BillGroup>money("Trung bình / hoá đơn", BillGroup::average).withWidth(150));
	private final ReportTable<VatRow> vatTable = new ReportTable<VatRow>(false,
			Column.<VatRow>text("Thuế suất", VatRow::label, 160),
			Column.<VatRow>money("Tiền voucher đã giảm (gồm VAT)", VatRow::amount).withWidth(210));
	private final ReportTable<VoucherReportRow> batchTable = new ReportTable<VoucherReportRow>(true,
			Column.<VoucherReportRow>text("Mã đợt", VoucherReportRow::batchId, 130),
			Column.<VoucherReportRow>text("Tên đợt", VoucherReportRow::name, 240),
			Column.<VoucherReportRow>text("Trạng thái", row -> Ui.label(row.status()), 90),
			Column.<VoucherReportRow>integer("Mã tạo", VoucherReportRow::created).withWidth(80),
			Column.<VoucherReportRow>integer("Phát hành", VoucherReportRow::issued).withWidth(90),
			Column.<VoucherReportRow>integer("Đã dùng", VoucherReportRow::used).withWidth(80),
			Column.<VoucherReportRow>percent("Tỉ lệ dùng", VoucherReportRow::useRate).withWidth(90),
			Column.<VoucherReportRow>integer("Hết hạn chưa dùng", VoucherReportRow::expiredUnused).withWidth(130),
			Column.<VoucherReportRow>integer("Đã huỷ", VoucherReportRow::cancelled).withWidth(80),
			Column.<VoucherReportRow>money("Tiền giảm", VoucherReportRow::discountAmount),
			Column.<VoucherReportRow>money("Doanh số hoá đơn có mã (gồm VAT)", VoucherReportRow::salesAmount)
					.withWidth(210),
			Column.<VoucherReportRow>money("Trung bình / hoá đơn",
					row -> row.billCount() == 0 ? null : row.averageBill()).withWidth(150))
			.defaultSort("Tiền giảm", SortOrder.DESCENDING);

	public VoucherReport_GUI() {
		super(false);
		JLabel note = new JLabel("<html>Hoá đơn tính theo ngày thanh toán tại cửa hàng bán, chưa trừ hàng trả."
				+ " Mã tạo, phát hành, huỷ, hết hạn tính theo ngày xảy ra trong kỳ; tỉ lệ dùng = số lần dùng / số mã"
				+ " phát hành trong kỳ. Lần dùng đã được khôi phục (khách trả cả hoá đơn) không tính.</html>");
		note.putClientProperty(FlatClientProperties.STYLE, "foreground: $Label.disabledForeground");

		JPanel bills = new JPanel(new BorderLayout(0, 4));
		bills.add(Ui.bold("Hoá đơn có và không có mã voucher"), BorderLayout.NORTH);
		bills.add(billTable.component(), BorderLayout.CENTER);
		JPanel vat = new JPanel(new BorderLayout(0, 4));
		vat.add(Ui.bold("Tiền voucher đã giảm theo thuế suất"), BorderLayout.NORTH);
		vat.add(vatTable.component(), BorderLayout.CENTER);
		JPanel top = new JPanel(new GridLayout(1, 2, 8, 0));
		top.add(bills);
		top.add(vat);
		top.setPreferredSize(new Dimension(900, 160));

		JPanel bottom = new JPanel(new BorderLayout(0, 4));
		bottom.add(lbl_summary, BorderLayout.NORTH);
		bottom.add(batchTable.component(), BorderLayout.CENTER);
		JSplitPane split = new JSplitPane(JSplitPane.VERTICAL_SPLIT, top, bottom);
		split.setResizeWeight(0);

		JPanel content = new JPanel(new BorderLayout(0, 6));
		content.add(note, BorderLayout.NORTH);
		content.add(split, BorderLayout.CENTER);
		start(content);
	}

	static String vatRateLabel(Double rate) {
		if (rate == null) {
			return "Không rõ thuế suất";
		}
		return rate == 0 ? "0% / không chịu thuế" : ReportFormat.decimal(rate, 1) + "%";
	}

	@Override
	protected String reportTitle() {
		return "Thống kê voucher";
	}

	@Override
	protected String fileName() {
		return "ThongKeVoucher";
	}

	@Override
	protected VoucherReportDto fetch(ReportFilter filter) {
		return api.voucherReport(filter.storeId(), filter.from(), filter.to());
	}

	@Override
	protected ReportHeader header(VoucherReportDto data) {
		return data.header();
	}

	@Override
	protected void clearContent() {
		billTable.clear();
		vatTable.clear();
		batchTable.clear();
		lbl_summary.setText("Các đợt phát hành voucher");
	}

	@Override
	protected void render(VoucherReportDto data, ReportFilter filter) {
		int bills = data.billsWithVoucher() + data.billsWithoutVoucher();
		billTable.show(List.of(
				new BillGroup("Có dùng mã voucher", data.billsWithVoucher(),
						ReportFormat.share(data.billsWithVoucher(), bills), data.salesWithVoucher()),
				new BillGroup("Không dùng mã voucher", data.billsWithoutVoucher(),
						ReportFormat.share(data.billsWithoutVoucher(), bills), data.salesWithoutVoucher())),
				new BillGroup("Tổng", bills, bills == 0 ? null : 100.0,
						data.salesWithVoucher() + data.salesWithoutVoucher()),
				false);
		List<VatRow> vatRows = new ArrayList<>();
		for (VoucherVatLine line : data.discountByVat()) {
			vatRows.add(new VatRow(vatRateLabel(line.rate()), line.discountAmount()));
		}
		vatTable.show(vatRows, new VatRow("Tổng", data.voucherDiscount()), false);
		batchTable.show(data.rows(), null, false);
		lbl_summary.setText("Các đợt phát hành voucher: " + ReportFormat.number(data.rows().size())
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
