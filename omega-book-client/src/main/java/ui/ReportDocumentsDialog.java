package ui;

import com.omegabook.client.swing.ExcelChooser;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.GridLayout;
import java.awt.Window;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.SwingUtilities;
import javax.swing.table.DefaultTableModel;

import com.formdev.flatlaf.FlatClientProperties;
import com.omegabook.client.api.OmegaBookApi;
import com.omegabook.client.export.ExcelFiles;
import com.omegabook.client.export.ReportExcel;
import com.omegabook.client.print.Money;
import com.omegabook.client.report.ReportFilterBar;
import com.omegabook.client.report.ReportFormat;
import com.omegabook.client.report.ReportScreen;
import com.omegabook.client.report.ReportTable;
import com.omegabook.client.report.ReportTable.Column;
import com.omegabook.client.session.ClientContext;
import com.omegabook.client.swing.Background;
import com.omegabook.client.swing.Toasts;
import com.omegabook.client.swing.Ui;
import com.omegabook.common.dto.report.ReportDocumentDto;
import com.omegabook.common.dto.report.ReportDocumentsDto;
import com.omegabook.common.dto.returns.ExchangeLineDto;
import com.omegabook.common.dto.returns.ReturnLineDto;
import com.omegabook.common.dto.returns.ReturnOrderDto;
import com.omegabook.common.dto.sales.BillDto;
import com.omegabook.common.dto.sales.BillLineDto;

/**
 * Các hoá đơn và đơn đổi trả đã duyệt tạo nên số liệu của một khoảng ngày (bấm vào cột biểu đồ hoặc bấm đúp một dòng
 * của màn hình Doanh thu). Bấm đúp một chứng từ để xem chi tiết.
 */
final class ReportDocumentsDialog {

	private final OmegaBookApi api = ClientContext.api();
	private final JDialog dialog;
	private final JLabel lbl_status = new JLabel("Đang tải chứng từ...");
	private final JButton btn_detail = Ui.button("Xem chi tiết", null);
	private final JButton btn_excel = Ui.button("Xuất Excel", "excel.svg");
	private final JButton btn_close = new JButton("Đóng");
	private final ReportTable<ReportDocumentDto> table = new ReportTable<>(true,
			Column.<ReportDocumentDto>text("Loại", d -> d.returnOrder() ? "Đổi trả" : "Hoá đơn", 80),
			Column.<ReportDocumentDto>text("Mã chứng từ", ReportDocumentDto::documentId, 150),
			Column.<ReportDocumentDto>dateTime("Thời gian", ReportDocumentDto::at),
			Column.<ReportDocumentDto>text("Cửa hàng", ReportDocumentDto::storeName, 140),
			Column.<ReportDocumentDto>text("Nhân viên", ReportDocumentDto::employeeName, 160),
			Column.<ReportDocumentDto>text("Khách hàng", ReportDocumentDto::customerName, 160),
			Column.<ReportDocumentDto>text("Thanh toán", d -> d.paymentMethod() == null ? null : d.paymentMethod().displayName(),
					90),
			Column.<ReportDocumentDto>money("Doanh số thuần (gồm VAT)", ReportDocumentDto::netSalesAmount),
			Column.<ReportDocumentDto>money("Doanh thu thuần", ReportDocumentDto::netRevenue),
			Column.<ReportDocumentDto>money("Lợi nhuận gộp", ReportDocumentDto::grossProfit)
					.whenEmpty("Chưa có giá vốn").profitOnly());
	private ReportDocumentsDto loaded;

	private ReportDocumentsDialog(Component parent, String title) {
		Window owner = parent == null ? null : SwingUtilities.getWindowAncestor(parent);
		dialog = new JDialog(owner, title, JDialog.ModalityType.APPLICATION_MODAL);
		JPanel root = new JPanel(new BorderLayout(0, 8));
		root.setBorder(BorderFactory.createEmptyBorder(10, 12, 10, 12));
		root.add(lbl_status, BorderLayout.NORTH);
		JScrollPane scroll = table.component();
		scroll.setPreferredSize(new Dimension(1150, 460));
		root.add(scroll, BorderLayout.CENTER);
		JPanel buttons = new JPanel(new BorderLayout());
		buttons.add(new JLabel("Bấm đúp một dòng để xem chi tiết chứng từ"), BorderLayout.WEST);
		buttons.add(Ui.row(btn_detail, btn_excel, btn_close), BorderLayout.EAST);
		root.add(buttons, BorderLayout.SOUTH);
		dialog.setContentPane(root);

		table.onDoubleClick(this::showDetail);
		btn_detail.addActionListener(e -> {
			int row = table.table().getSelectedRow();
			List<ReportDocumentDto> rows = table.viewRows();
			if (row < 0 || row >= rows.size()) {
				Toasts.info("Chọn một chứng từ để xem chi tiết");
				return;
			}
			showDetail(rows.get(row));
		});
		btn_excel.addActionListener(e -> export());
		btn_close.addActionListener(e -> dialog.dispose());
		btn_excel.setEnabled(false);
		dialog.pack();
		dialog.setLocationRelativeTo(owner);
	}

	/**
	 * Mở danh sách chứng từ của khoảng ngày (chặn tới khi đóng; dữ liệu tải nền).
	 *
	 * @param storeId {@code null}: mọi cửa hàng được xem
	 */
	static void show(Component parent, String storeId, LocalDate from, LocalDate to) {
		ReportDocumentsDialog view = new ReportDocumentsDialog(parent,
				"Chứng từ " + ReportFormat.range(from, to));
		view.load(storeId, from, to);
		view.dialog.setVisible(true);
	}

	private void load(String storeId, LocalDate from, LocalDate to) {
		Background.run(() -> api.reportDocuments(storeId, from, to), result -> {
			loaded = result;
			table.show(result.documents(), null, result.header().profitVisible());
			double revenue = result.documents().stream().mapToDouble(ReportDocumentDto::netRevenue).sum();
			String text = ReportFilterBar.describeLines(result.header(), null).get(0) + "  ·  "
					+ result.documents().size() + " chứng từ  ·  Doanh thu thuần: " + ReportFormat.money(revenue);
			if (result.truncated()) {
				text += "  ·  Chỉ hiện các chứng từ mới nhất, chọn khoảng ngày ngắn hơn để xem hết";
				lbl_status.putClientProperty(FlatClientProperties.STYLE, "foreground: $Actions.Red");
			}
			lbl_status.setText(text);
			btn_excel.setEnabled(!result.documents().isEmpty());
		}, error -> {
			lbl_status.setText("Không tải được chứng từ: " + Toasts.message(error));
			lbl_status.putClientProperty(FlatClientProperties.STYLE, "foreground: $Actions.Red");
		});
	}

	private void export() {
		ReportDocumentsDto current = loaded;
		if (current == null) {
			return;
		}
		List<String> lines = new ArrayList<>(ReportFilterBar.describeLines(current.header(), null));
		if (current.truncated()) {
			lines.add("Danh sách chỉ gồm các chứng từ mới nhất (bị giới hạn số dòng)");
		}
		ReportExcel workbook = new ReportExcel("Chứng từ của số liệu thống kê", lines,
				List.of(new ReportExcel.SheetData("Chứng từ", List.of(table.toExcel(null)))));
		Path file = ExcelChooser.chooseSaveFile(dialog,
				"ChungTu_" + current.header().from() + "_" + current.header().to() + ".xlsx");
		if (file == null) {
			return;
		}
		String exportedBy = ReportScreen.exportedBy();
		LocalDateTime now = LocalDateTime.now();
		Background.run(() -> {
			workbook.writeTo(file, now, exportedBy);
			return file;
		}, saved -> Toasts.success("Đã xuất chứng từ ra " + saved.getFileName()),
				error -> Toasts.error("Không thể xuất file Excel: ", error));
	}

	// ---------------------------------------------------------------- chi tiết chứng từ

	private void showDetail(ReportDocumentDto document) {
		dialog.setCursor(Cursor.getPredefinedCursor(Cursor.WAIT_CURSOR));
		if (document.returnOrder()) {
			Background.run(() -> api.returnOrder(document.documentId()), order -> {
				dialog.setCursor(null);
				JOptionPane.showMessageDialog(dialog, returnPanel(order), "Đơn đổi trả " + order.returnOrderId(),
						JOptionPane.PLAIN_MESSAGE);
			}, this::detailFailed);
		} else {
			Background.run(() -> api.bill(document.documentId()), bill -> {
				dialog.setCursor(null);
				JOptionPane.showMessageDialog(dialog, billPanel(bill), "Hoá đơn " + bill.orderId(),
						JOptionPane.PLAIN_MESSAGE);
			}, this::detailFailed);
		}
	}

	private void detailFailed(Throwable error) {
		dialog.setCursor(null);
		Toasts.error("Không xem được chi tiết chứng từ: ", error);
	}

	private static JPanel billPanel(BillDto bill) {
		JPanel info = new JPanel(new GridLayout(0, 4, 8, 4));
		field(info, "Thời gian", Ui.format(bill.orderAt()));
		field(info, "Cửa hàng", bill.storeName());
		field(info, "Nhân viên", bill.employeeName());
		field(info, "Khách hàng", bill.customer() == null ? "" : bill.customer().name());
		field(info, "Thanh toán", Ui.label(bill.paymentMethod()));
		field(info, "Tạm tính", Money.vnd(bill.subTotal()));
		field(info, "Giảm giá hoá đơn", Money.vnd(bill.orderDiscount()));
		field(info, "Voucher", Ui.text(bill.voucherCode()));
		field(info, "Giảm voucher", Money.vnd(bill.voucherDiscount()));
		field(info, "Tổng tiền", Money.vnd(bill.totalDue()));
		DefaultTableModel lines = Ui.readOnlyModel("Mã sản phẩm", "Tên sản phẩm", "Số lượng", "Đơn giá", "VAT",
				"Giảm giá", "Thành tiền", "Khuyến mãi");
		for (BillLineDto line : bill.lines()) {
			lines.addRow(new Object[] { line.productId(), line.productName(), line.quantity(),
					Money.vnd(line.unitPrice()), ReportFormat.decimal(line.vat(), 1) + "%",
					Money.vnd(line.discountAmount()), Money.vnd(line.lineTotal()), Ui.text(line.promotionName()) });
		}
		return detailPanel(info, "Sản phẩm", lines, new int[] { 2, 3, 4, 5, 6 }, null, null);
	}

	private static JPanel returnPanel(ReturnOrderDto order) {
		JPanel info = new JPanel(new GridLayout(0, 4, 8, 4));
		field(info, "Hoá đơn gốc", order.orderId());
		field(info, "Loại", Ui.label(order.type()));
		field(info, "Người lập", order.employeeName());
		field(info, "Duyệt lúc", Ui.format(order.decidedAt()));
		field(info, "Khách hàng", order.customer() == null ? "" : order.customer().name());
		field(info, "Giá trị hàng trả", Money.vnd(order.returnValue()));
		field(info, "Giá trị hàng giao", Money.vnd(order.exchangeValue()));
		field(info, "Lý do", order.reason());
		DefaultTableModel returned = Ui.readOnlyModel("Mã sản phẩm", "Tên sản phẩm", "Số lượng trả", "Giá trị");
		for (ReturnLineDto line : order.lines()) {
			returned.addRow(new Object[] { line.productId(), line.productName(), line.quantity(),
					Money.vnd(line.amount()) });
		}
		DefaultTableModel exchanged = Ui.readOnlyModel("Mã sản phẩm", "Tên sản phẩm", "Số lượng giao", "Đơn giá",
				"Thành tiền");
		for (ExchangeLineDto line : order.exchangeItems()) {
			exchanged.addRow(new Object[] { line.productId(), line.productName(), line.quantity(),
					Money.vnd(line.unitPrice() - line.unitDiscount()), Money.vnd(line.lineTotal()) });
		}
		return detailPanel(info, "Hàng khách trả", returned, new int[] { 2, 3 },
				order.exchangeItems().isEmpty() ? null : exchanged, new int[] { 2, 3, 4 });
	}

	private static void field(JPanel info, String name, String value) {
		info.add(Ui.bold(name + ":"));
		info.add(new JLabel(Ui.text(value)));
	}

	private static JPanel detailPanel(JPanel info, String linesTitle, DefaultTableModel lines, int[] right,
			DefaultTableModel extra, int[] extraRight) {
		JPanel panel = new JPanel(new BorderLayout(0, 8));
		panel.add(info, BorderLayout.NORTH);
		JPanel tables = new JPanel(new GridLayout(extra == null ? 1 : 2, 1, 0, 8));
		tables.add(Ui.titled(linesTitle, scroll(lines, right)));
		if (extra != null) {
			tables.add(Ui.titled("Hàng giao khi đổi", scroll(extra, extraRight)));
		}
		panel.add(tables, BorderLayout.CENTER);
		return panel;
	}

	private static JScrollPane scroll(DefaultTableModel model, int[] right) {
		JTable table = Ui.table(model);
		Ui.alignRight(table, right);
		JScrollPane scroll = new JScrollPane(table);
		scroll.setPreferredSize(new Dimension(820, Math.min(260, 40 + model.getRowCount() * 28)));
		return scroll;
	}
}
