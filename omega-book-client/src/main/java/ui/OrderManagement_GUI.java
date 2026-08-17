package ui;

import com.omegabook.client.swing.ExcelChooser;
import java.awt.BorderLayout;
import java.awt.GridLayout;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.table.DefaultTableModel;

import com.formdev.flatlaf.FlatClientProperties;
import com.omegabook.client.api.BillQuery;
import com.omegabook.client.api.OmegaBookApi;
import com.omegabook.client.export.ExcelFiles;
import com.omegabook.client.export.ExcelTable;
import com.omegabook.client.print.BillPdfWriter;
import com.omegabook.client.print.Money;
import com.omegabook.client.session.ClientContext;
import com.omegabook.client.swing.Background;
import com.omegabook.client.swing.BusyGuard;
import com.omegabook.client.swing.Toasts;
import com.omegabook.client.swing.Ui;
import com.omegabook.common.dto.common.PageResponse;
import com.omegabook.common.dto.sales.BillDto;
import com.omegabook.common.dto.sales.BillLineDto;
import com.omegabook.common.dto.sales.BillSummaryDto;
import com.toedter.calendar.JDateChooser;

/**
 * Quản lí đơn bán qua REST API: lọc, phân trang, xem chi tiết, in lại hóa đơn, xuất Excel.
 * <p>
 * Hệ thống cũ tải mọi hóa đơn (kể cả đơn tạm) về máy rồi lọc theo tạm tính; ở đây server lọc và phân
 * trang, chỉ hóa đơn đã thanh toán, lọc theo số tiền khách trả.
 *
 * @author KienTran
 */
public final class OrderManagement_GUI extends JPanel {

	private static final long serialVersionUID = -6460996943274194358L;
	private static final int PAGE_SIZE = 50;
	private static final String[] PRICE_FILTER = { "Tất cả", "Dưới 100.000đ", "Từ 100.000đ đến dưới 500.000đ",
			"Từ 500.000đ đến dưới 1.000.000đ", "Từ 1.000.000đ" };
	private static final Double[][] PRICE_RANGES = { { null, null }, { null, 100_000.0 },
			{ 100_000.0, 500_000.0 }, { 500_000.0, 1_000_000.0 }, { 1_000_000.0, null } };

	private final transient OmegaBookApi api = ClientContext.api();

	private final JTextField txt_orderID = new JTextField(12);
	private final JTextField txt_customer = new JTextField(16);
	private final JDateChooser date_from = Ui.dateChooser();
	private final JDateChooser date_to = Ui.dateChooser();
	private final JComboBox<String> cmb_price = new JComboBox<>(PRICE_FILTER);
	private final JButton btn_search = Ui.button("Lọc", "filter.svg");
	private final JButton btn_refresh = Ui.button("Làm mới", "refresh.svg");
	private final JButton btn_previous = Ui.button(null, "prev.svg");
	private final JButton btn_next = Ui.button(null, "next.svg");
	private final JLabel lbl_page = new JLabel("0/0");
	private final JButton btn_print = Ui.button("In lại hóa đơn", null);
	private final JButton btn_excel = Ui.button("Xuất Excel", "excel.svg");

	private final DefaultTableModel tblModel_order = Ui.readOnlyModel("Mã hóa đơn", "Ngày mua", "Nhân viên",
			"Khách hàng", "Số điện thoại", "Thanh toán", "Tổng tiền", "Đơn đổi trả");
	private final JTable tbl_order = Ui.table(tblModel_order);
	private final DefaultTableModel tblModel_detail = Ui.readOnlyModel("Mã sản phẩm", "Tên sản phẩm", "Số lượng",
			"Đơn giá", "Giảm giá", "Thành tiền", "Khuyến mãi");
	private final JTable tbl_detail = Ui.table(tblModel_detail);

	private final JLabel lbl_customer = new JLabel();
	private final JLabel lbl_employee = new JLabel();
	private final JLabel lbl_store = new JLabel();
	private final JLabel lbl_promotion = new JLabel();
	private final JLabel lbl_voucher = new JLabel();
	private final JLabel lbl_subTotal = new JLabel();
	private final JLabel lbl_totalDue = new JLabel();
	private final JLabel lbl_payment = new JLabel();
	private final JLabel lbl_points = new JLabel();

	private final transient BusyGuard guard = new BusyGuard(this, btn_search, btn_refresh, btn_previous, btn_next,
			btn_print, btn_excel);

	private transient BillQuery query = BillQuery.ALL;
	private transient List<BillSummaryDto> bills = List.of();
	private int page;
	private int totalPages;
	/** Hóa đơn đang xem chi tiết; tải theo yêu cầu, bỏ qua kết quả cũ khi người dùng đã chọn dòng khác. */
	private transient BillDto shownBill;
	private int detailRequest;

	public OrderManagement_GUI() {
		initComponents();
		load(BillQuery.ALL, 0);
	}

	private void initComponents() {
		setLayout(new BorderLayout(0, 6));
		setBorder(BorderFactory.createEmptyBorder(6, 6, 6, 6));

		txt_orderID.putClientProperty(FlatClientProperties.PLACEHOLDER_TEXT, "Mã hóa đơn");
		txt_customer.putClientProperty(FlatClientProperties.PLACEHOLDER_TEXT, "Mã, tên hoặc SĐT khách hàng");
		txt_orderID.addActionListener(e -> search());
		txt_customer.addActionListener(e -> search());
		btn_search.addActionListener(e -> search());
		btn_refresh.addActionListener(e -> {
			txt_orderID.setText("");
			txt_customer.setText("");
			date_from.setDate(null);
			date_to.setDate(null);
			cmb_price.setSelectedIndex(0);
			load(BillQuery.ALL, 0);
		});
		JPanel filters = Ui.row(new JLabel("Hóa đơn:"), txt_orderID, new JLabel("Khách hàng:"), txt_customer,
				new JLabel("Từ ngày:"), date_from, new JLabel("Đến ngày:"), date_to, new JLabel("Tổng tiền:"),
				cmb_price, btn_search, btn_refresh);
		add(Ui.titled("Lọc hóa đơn", filters), BorderLayout.NORTH);

		Ui.alignRight(tbl_order, 1, 6, 7);
		Ui.columnWidths(tbl_order, 140, 130, 150, 180, 110, 90, 110, 80);
		tbl_order.getSelectionModel().addListSelectionListener(e -> {
			if (!e.getValueIsAdjusting()) {
				showSelectedBill();
			}
		});
		tbl_order.addMouseListener(new MouseAdapter() {
			@Override
			public void mouseClicked(MouseEvent event) {
				if (event.getClickCount() == 2 && event.getButton() == MouseEvent.BUTTON1) {
					printSelected();
				}
			}
		});
		btn_previous.addActionListener(e -> load(query, page - 1));
		btn_next.addActionListener(e -> load(query, page + 1));
		btn_excel.addActionListener(e -> exportExcel());
		btn_print.addActionListener(e -> printSelected());
		btn_print.setToolTipText("Xuất PDF hóa đơn đang chọn (hoặc nhấp đúp vào hóa đơn)");

		JPanel list = new JPanel(new BorderLayout());
		list.add(new JScrollPane(tbl_order), BorderLayout.CENTER);
		JPanel paging = new JPanel(new BorderLayout());
		paging.add(Ui.row(btn_previous, lbl_page, btn_next), BorderLayout.WEST);
		paging.add(Ui.row(btn_print, btn_excel), BorderLayout.EAST);
		list.add(paging, BorderLayout.SOUTH);

		JPanel info = new JPanel(new GridLayout(5, 4, 8, 4));
		info.add(Ui.bold("Khách hàng:"));
		info.add(lbl_customer);
		info.add(Ui.bold("Tạm tính:"));
		info.add(lbl_subTotal);
		info.add(Ui.bold("Nhân viên:"));
		info.add(lbl_employee);
		info.add(Ui.bold("Khách trả:"));
		info.add(lbl_totalDue);
		info.add(Ui.bold("Cửa hàng:"));
		info.add(lbl_store);
		info.add(Ui.bold("Thanh toán:"));
		info.add(lbl_payment);
		info.add(Ui.bold("Khuyến mãi:"));
		info.add(lbl_promotion);
		info.add(Ui.bold("Điểm tích lũy:"));
		info.add(lbl_points);
		info.add(Ui.bold("Voucher:"));
		info.add(lbl_voucher);
		info.add(new JLabel());
		info.add(new JLabel());

		Ui.alignRight(tbl_detail, 2, 3, 4, 5);
		Ui.columnWidths(tbl_detail, 110, 260, 70, 100, 100, 110, 220);
		JPanel detail = new JPanel(new BorderLayout(0, 6));
		detail.add(info, BorderLayout.NORTH);
		detail.add(new JScrollPane(tbl_detail), BorderLayout.CENTER);

		JSplitPane split = new JSplitPane(JSplitPane.VERTICAL_SPLIT, Ui.titled("Danh sách hóa đơn", list),
				Ui.titled("Chi tiết hóa đơn", detail));
		split.setResizeWeight(0.55);
		add(split, BorderLayout.CENTER);
		clearDetail();
	}

	private void search() {
		LocalDate from = Ui.localDate(date_from);
		LocalDate to = Ui.localDate(date_to);
		if (from != null && to != null && from.isAfter(to)) {
			Toasts.warning("Ngày bắt đầu phải trước hoặc bằng ngày kết thúc");
			return;
		}
		Double[] range = PRICE_RANGES[Math.max(0, cmb_price.getSelectedIndex())];
		load(new BillQuery(txt_orderID.getText().trim(), txt_customer.getText().trim(), null, from, to, range[0],
				range[1]), 0);
	}

	private void load(BillQuery newQuery, int newPage) {
		guard.run(() -> api.searchBills(newQuery, Math.max(0, newPage), PAGE_SIZE), result -> {
			query = newQuery;
			render(result);
			if (result.content().isEmpty() && newQuery != BillQuery.ALL) {
				Toasts.info("Không có hóa đơn nào khớp điều kiện lọc");
			}
		}, "Không thể tải danh sách hóa đơn: ");
	}

	private void render(PageResponse<BillSummaryDto> result) {
		bills = result.content();
		page = result.page();
		totalPages = result.totalPages();
		tblModel_order.setRowCount(0);
		for (BillSummaryDto bill : bills) {
			tblModel_order.addRow(new Object[] { bill.orderId(), Ui.format(bill.orderAt()), bill.employeeName(),
					bill.customerName(), bill.customerPhone(),
					bill.paymentMethod() == null ? "" : bill.paymentMethod().displayName(), Money.vnd(bill.totalDue()),
					bill.returnCount() == 0 ? "" : Integer.toString(bill.returnCount()) });
		}
		lbl_page.setText(totalPages == 0 ? "0/0" : (page + 1) + "/" + totalPages);
		btn_previous.setEnabled(page > 0);
		btn_next.setEnabled(page + 1 < totalPages);
		clearDetail();
	}

	private BillSummaryDto selectedSummary() {
		int row = tbl_order.getSelectedRow();
		return row < 0 ? null : bills.get(tbl_order.convertRowIndexToModel(row));
	}

	private void showSelectedBill() {
		BillSummaryDto summary = selectedSummary();
		int request = ++detailRequest;
		if (summary == null) {
			clearDetail();
			return;
		}
		Background.run(() -> api.bill(summary.orderId()), bill -> {
			if (request == detailRequest) {
				showDetail(bill);
			}
		}, error -> {
			if (request == detailRequest) {
				Toasts.error("Không thể tải chi tiết hóa đơn: ", error);
			}
		});
	}

	private void showDetail(BillDto bill) {
		shownBill = bill;
		lbl_customer.setText(bill.customer().name() + " - " + Ui.text(bill.customer().phoneNumber()));
		lbl_employee.setText(bill.employeeName());
		lbl_store.setText(Ui.text(bill.storeName()));
		lbl_promotion.setText(bill.promotion() == null ? "Không"
				: bill.promotion().promotion().name() + " (-" + Money.vnd(bill.orderDiscount()) + ")");
		lbl_voucher.setText(voucherText(bill.voucherCode(), bill.voucherDiscount()));
		lbl_subTotal.setText(Money.vnd(bill.subTotal()));
		lbl_totalDue.setText(Money.vnd(bill.totalDue()));
		lbl_payment.setText(bill.paymentMethod().displayName());
		lbl_points.setText(bill.pointsEarned() > 0 ? "+" + bill.pointsEarned() : "0");
		tblModel_detail.setRowCount(0);
		for (BillLineDto line : bill.lines()) {
			tblModel_detail.addRow(new Object[] { line.productId(), line.productName(), line.quantity(),
					Money.vnd(line.unitPrice()), Money.vnd(line.discountAmount()), Money.vnd(line.lineTotal()),
					line.promotionName() == null ? ""
							: line.promotionName() + (line.returnable() ? "" : " - không đổi trả") });
		}
		btn_print.setEnabled(true);
	}

	private void clearDetail() {
		shownBill = null;
		for (JLabel label : new JLabel[] { lbl_customer, lbl_employee, lbl_store, lbl_promotion, lbl_voucher, lbl_subTotal,
				lbl_totalDue, lbl_payment, lbl_points }) {
			label.setText("");
		}
		tblModel_detail.setRowCount(0);
		btn_print.setEnabled(false);
	}

	private void printSelected() {
		BillDto bill = shownBill;
		BillSummaryDto selected = selectedSummary();
		if (bill == null || selected == null || !bill.orderId().equals(selected.orderId())) {
			Toasts.info("Chọn một hóa đơn để in");
			return;
		}
		guard.run(() -> {
			Path file = BillPdfWriter.write(bill);
			return BillPdfWriter.open(file) ? null : file;
		}, notOpened -> {
			if (notOpened != null) {
				Toasts.info("Đã lưu hóa đơn tại " + notOpened);
			}
		}, "Không thể xuất file hóa đơn: ");
	}

	/** Xuất mọi hóa đơn khớp bộ lọc đang dùng (không chỉ trang đang xem). */
	private void exportExcel() {
		Path file = ExcelChooser.chooseSaveFile(this, "DanhSachHoaDon.xlsx");
		if (file == null) {
			return;
		}
		BillQuery exportQuery = query;
		guard.run(() -> {
			List<BillSummaryDto> all = api.allBills(exportQuery);
			excelTable(all).writeTo(file, LocalDateTime.now());
			return all.size();
		}, count -> Toasts.success("Đã xuất " + count + " hóa đơn ra " + file.getFileName()),
				"Không thể xuất file Excel: ");
	}

	static ExcelTable excelTable(List<BillSummaryDto> list) {
		List<List<Object>> rows = new ArrayList<>();
		for (BillSummaryDto bill : list) {
			rows.add(Arrays.asList(bill.orderId(), bill.orderAt(), bill.employeeId(), bill.employeeName(),
					bill.customerId(), bill.customerName(), bill.customerPhone(), bill.subTotal(), bill.totalDue(),
					bill.paymentMethod() == null ? "" : bill.paymentMethod().displayName(), bill.returnCount(),
					bill.voucherCode() == null ? "" : bill.voucherCode(), bill.voucherDiscount()));
		}
		return new ExcelTable("Danh sách hóa đơn",
				List.of("Mã hóa đơn", "Ngày mua", "Mã nhân viên", "Nhân viên", "Mã khách hàng", "Khách hàng",
						"Số điện thoại", "Tạm tính", "Khách trả", "Hình thức thanh toán", "Số đơn đổi trả", "Voucher",
						"Giảm voucher"),
				rows);
	}

	/** Mã voucher kèm tiền giảm, "Không" nếu hoá đơn không dùng voucher. */
	static String voucherText(String code, double discount) {
		if (code == null && discount <= 0) {
			return "Không";
		}
		return (code == null ? "" : code + " ") + "(-" + Money.vnd(discount) + ")";
	}
}
