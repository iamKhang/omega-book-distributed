package ui;

import java.awt.BorderLayout;
import java.awt.Dimension;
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
import com.omegabook.common.dto.report.PromotionReportDto;
import com.omegabook.common.dto.report.PromotionReportRow;
import com.omegabook.common.dto.report.ReportHeader;
import com.omegabook.common.enums.PromotionKind;

/**
 * Thống kê khuyến mãi: hiệu quả từng chương trình trong kỳ và so sánh hoá đơn có / không có khuyến mãi.
 */
public final class PromotionReport_GUI extends ReportScreen<PromotionReportDto> {

	private static final long serialVersionUID = 1L;

	/** Một dòng so sánh hoá đơn có / không có khuyến mãi. */
	private record BillGroup(String label, int bills, Double billShare, double sales) {

		Double average() {
			return bills == 0 ? null : sales / bills;
		}
	}

	private final JLabel lbl_summary = Ui.bold(" ");
	private final ReportTable<BillGroup> billTable = new ReportTable<BillGroup>(false,
			Column.<BillGroup>text("Hoá đơn", BillGroup::label, 220),
			Column.<BillGroup>integer("Số hoá đơn", BillGroup::bills).withWidth(100),
			Column.<BillGroup>percent("Tỉ lệ hoá đơn", BillGroup::billShare).withWidth(110),
			Column.<BillGroup>money("Doanh số (gồm VAT)", BillGroup::sales).withWidth(150),
			Column.<BillGroup>money("Trung bình / hoá đơn", BillGroup::average).withWidth(150));
	private final ReportTable<PromotionReportRow> promotionTable = new ReportTable<PromotionReportRow>(true,
			Column.<PromotionReportRow>text("Mã chương trình", PromotionReportRow::promotionId, 120),
			Column.<PromotionReportRow>text("Tên chương trình", PromotionReportRow::name, 260),
			Column.<PromotionReportRow>text("Loại", PromotionReportRow::kind, 130),
			Column.<PromotionReportRow>integer("Số hoá đơn", PromotionReportRow::billCount).withWidth(100),
			Column.<PromotionReportRow>integer("Số lượng hàng",
					row -> row.kind() == PromotionKind.ORDER ? null : row.quantity()).withWidth(110),
			Column.<PromotionReportRow>money("Tiền giảm", PromotionReportRow::discountAmount),
			Column.<PromotionReportRow>money("Doanh số được giảm (gồm VAT)", PromotionReportRow::salesAmount)
					.withWidth(190),
			Column.<PromotionReportRow>money("Trung bình / hoá đơn", PromotionReportRow::averagePerBill)
					.withWidth(150))
			.defaultSort("Tiền giảm", SortOrder.DESCENDING);

	public PromotionReport_GUI() {
		super(false);
		JLabel note = new JLabel("<html>Số liệu theo ngày thanh toán hoá đơn, chưa trừ hàng trả. Chỉ có từ khi hoá đơn"
				+ " ghi chương trình khuyến mãi (giai đoạn 6); hoá đơn cũ hơn tính là không có khuyến mãi. Doanh số"
				+ " được giảm: của các dòng được giảm (khuyến mãi sản phẩm) hoặc của cả hoá đơn (khuyến mãi hoá"
				+ " đơn).</html>");
		note.putClientProperty(FlatClientProperties.STYLE, "foreground: $Label.disabledForeground");

		JPanel top = new JPanel(new BorderLayout(0, 4));
		top.add(Ui.bold("Hoá đơn có và không có khuyến mãi"), BorderLayout.NORTH);
		top.add(billTable.component(), BorderLayout.CENTER);
		billTable.component().setPreferredSize(new Dimension(600, 150));
		JPanel bottom = new JPanel(new BorderLayout(0, 4));
		bottom.add(lbl_summary, BorderLayout.NORTH);
		bottom.add(promotionTable.component(), BorderLayout.CENTER);
		JSplitPane split = new JSplitPane(JSplitPane.VERTICAL_SPLIT, top, bottom);
		split.setResizeWeight(0);

		JPanel content = new JPanel(new BorderLayout(0, 6));
		content.add(note, BorderLayout.NORTH);
		content.add(split, BorderLayout.CENTER);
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

	@Override
	protected PromotionReportDto fetch(ReportFilter filter) {
		return api.promotionReport(filter.storeId(), filter.from(), filter.to());
	}

	@Override
	protected ReportHeader header(PromotionReportDto data) {
		return data.header();
	}

	@Override
	protected void clearContent() {
		billTable.clear();
		promotionTable.clear();
		lbl_summary.setText("Các chương trình khuyến mãi");
	}

	@Override
	protected void render(PromotionReportDto data, ReportFilter filter) {
		int bills = data.billsWithPromotion() + data.billsWithoutPromotion();
		billTable.show(List.of(
				new BillGroup("Có khuyến mãi", data.billsWithPromotion(),
						ReportFormat.share(data.billsWithPromotion(), bills), data.salesWithPromotion()),
				new BillGroup("Không có khuyến mãi", data.billsWithoutPromotion(),
						ReportFormat.share(data.billsWithoutPromotion(), bills), data.salesWithoutPromotion())),
				new BillGroup("Tổng", bills, bills == 0 ? null : 100.0,
						data.salesWithPromotion() + data.salesWithoutPromotion()),
				false);
		promotionTable.show(data.rows(), null, false);
		double discount = data.rows().stream().mapToDouble(PromotionReportRow::discountAmount).sum();
		lbl_summary.setText("Các chương trình khuyến mãi: " + ReportFormat.number(data.rows().size())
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
