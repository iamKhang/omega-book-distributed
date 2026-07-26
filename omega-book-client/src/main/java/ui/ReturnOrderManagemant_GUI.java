package ui;

import java.awt.BorderLayout;
import java.awt.GridLayout;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.table.DefaultTableModel;

import com.formdev.flatlaf.FlatClientProperties;
import com.omegabook.client.api.ApiException;
import com.omegabook.client.api.OmegaBookApi;
import com.omegabook.client.api.ReturnQuery;
import com.omegabook.client.print.BillPdfWriter;
import com.omegabook.client.print.Money;
import com.omegabook.client.print.ReturnPdfWriter;
import com.omegabook.client.session.ClientContext;
import com.omegabook.client.session.RegisterPreference;
import com.omegabook.client.swing.Background;
import com.omegabook.client.swing.BusyGuard;
import com.omegabook.client.swing.Toasts;
import com.omegabook.client.swing.Ui;
import com.omegabook.common.dto.common.PageResponse;
import com.omegabook.common.dto.returns.BankAccount;
import com.omegabook.common.dto.returns.ExchangeLineDto;
import com.omegabook.common.dto.returns.ReturnLineDto;
import com.omegabook.common.dto.returns.ReturnOrderDto;
import com.omegabook.common.dto.returns.ReturnOrderSummaryDto;
import com.omegabook.common.enums.PaymentMethod;
import com.omegabook.common.enums.Permission;
import com.omegabook.common.enums.RefundStatus;
import com.omegabook.common.enums.ReturnStatus;
import com.omegabook.common.enums.ReturnType;
import com.omegabook.common.error.ApiErrorCode;
import com.toedter.calendar.JDateChooser;

/**
 * Quản lí đơn đổi trả qua REST API. Cửa hàng trưởng và nhân viên bán hàng xác nhận hoặc từ chối đơn đang
 * chờ; kế toán chỉ xem.
 * <p>
 * Khi xác nhận, server nhập lại kho phần hàng còn nguyên vẹn, xuất kho hàng đổi, trừ/cộng điểm và mở khoản
 * chờ hoàn tiền cho kế toán - tất cả trong một transaction. Hệ thống cũ chỉ đổi trạng thái đơn và nhập lại
 * kho toàn bộ hàng trả (kể cả hàng lỗi).
 *
 * @author Như Tâm
 */
public class ReturnOrderManagemant_GUI extends JPanel {

	private static final long serialVersionUID = 4919419066718466236L;
	private static final int PAGE_SIZE = 50;
	private static final String[] TYPE_FILTER = { "Tất cả loại", "Trả hàng", "Đổi hàng" };
	private static final ReturnType[] TYPES = { null, ReturnType.REFUND, ReturnType.EXCHANGE };
	private static final String[] STATUS_FILTER = { "Tất cả trạng thái", "Đang chờ", "Đã xác nhận", "Đã từ chối" };
	private static final ReturnStatus[] STATUSES = { null, ReturnStatus.PENDING, ReturnStatus.APPROVED,
			ReturnStatus.REJECTED };
	private static final String[] REFUND_FILTER = { "Tất cả", "Chờ hoàn tiền", "Đã hoàn tiền" };
	private static final RefundStatus[] REFUND_STATUSES = { null, RefundStatus.PENDING, RefundStatus.REFUNDED };

	private final transient OmegaBookApi api = ClientContext.api();
	/** Quyền xác nhận/từ chối; server kiểm tra lại tại cửa hàng lập đơn. */
	private final boolean canDecide = ClientContext.canAnywhere(Permission.RETURN_APPROVE);

	private final JTextField txt_search = new JTextField(16);
	private final JComboBox<String> cmb_type = new JComboBox<>(TYPE_FILTER);
	private final JComboBox<String> cmb_status = new JComboBox<>(STATUS_FILTER);
	private final JComboBox<String> cmb_refund = new JComboBox<>(REFUND_FILTER);
	private final JDateChooser date_from = Ui.dateChooser();
	private final JDateChooser date_to = Ui.dateChooser();
	private final JButton btn_search = Ui.button("Lọc", "filter.svg");
	private final JButton btn_refresh = Ui.button("Làm mới", "refresh.svg");
	private final JButton btn_previous = Ui.button(null, "prev.svg");
	private final JButton btn_next = Ui.button(null, "next.svg");
	private final JLabel lbl_page = new JLabel("0/0");

	private final DefaultTableModel tblModel_returns = Ui.readOnlyModel("Mã đơn", "Hóa đơn", "Ngày lập", "Loại",
			"Trạng thái", "Khách hàng", "Nhân viên lập", "Hoàn cho khách", "Khách trả thêm", "Hoàn tiền");
	private final JTable tbl_returns = Ui.table(tblModel_returns);
	private final DefaultTableModel tblModel_lines = Ui.readOnlyModel("Mã sản phẩm", "Tên sản phẩm", "SL trả",
			"Nhập lại kho", "Tiền hoàn");
	private final JTable tbl_lines = Ui.table(tblModel_lines);
	private final DefaultTableModel tblModel_exchange = Ui.readOnlyModel("Mã sản phẩm", "Tên sản phẩm", "SL",
			"Đơn giá", "Giảm/SP", "Thành tiền");
	private final JTable tbl_exchange = Ui.table(tblModel_exchange);

	private final JLabel lbl_customer = new JLabel();
	private final JLabel lbl_reason = new JLabel();
	private final JLabel lbl_decided = new JLabel();
	private final JLabel lbl_money = new JLabel();
	private final JLabel lbl_bank = new JLabel();
	private final JLabel lbl_refundState = new JLabel();
	private final JLabel lbl_points = new JLabel();
	private final JLabel lbl_note = new JLabel();

	private final JButton btn_approve = Ui.primaryButton("Xác nhận", "check.svg");
	private final JButton btn_reject = Ui.button("Từ chối", "close.svg");
	private final JButton btn_print = Ui.button("In phiếu", null);

	private final transient BusyGuard guard = new BusyGuard(this, btn_search, btn_refresh, btn_previous, btn_next,
			btn_approve, btn_reject, btn_print);

	private transient ReturnQuery query = ReturnQuery.ALL;
	private transient List<ReturnOrderSummaryDto> orders = List.of();
	private int page;
	private int totalPages;
	private transient ReturnOrderDto shown;
	private int detailRequest;

	public ReturnOrderManagemant_GUI() {
		initComponents();
		load(ReturnQuery.ALL, 0, null);
	}

	private void initComponents() {
		setLayout(new BorderLayout(0, 6));
		setBorder(BorderFactory.createEmptyBorder(6, 6, 6, 6));

		txt_search.putClientProperty(FlatClientProperties.PLACEHOLDER_TEXT, "Mã đơn, hóa đơn, SĐT, tên khách");
		txt_search.addActionListener(e -> search());
		btn_search.addActionListener(e -> search());
		btn_refresh.addActionListener(e -> {
			txt_search.setText("");
			cmb_type.setSelectedIndex(0);
			cmb_status.setSelectedIndex(0);
			cmb_refund.setSelectedIndex(0);
			date_from.setDate(null);
			date_to.setDate(null);
			load(ReturnQuery.ALL, 0, null);
		});
		add(Ui.titled("Lọc đơn đổi trả", Ui.row(txt_search, cmb_type, cmb_status, new JLabel("Hoàn tiền:"),
				cmb_refund, new JLabel("Từ:"), date_from, new JLabel("Đến:"), date_to, btn_search, btn_refresh)),
				BorderLayout.NORTH);

		Ui.alignRight(tbl_returns, 2, 7, 8);
		Ui.columnWidths(tbl_returns, 140, 130, 120, 80, 90, 160, 140, 110, 110, 100);
		tbl_returns.getSelectionModel().addListSelectionListener(e -> {
			if (!e.getValueIsAdjusting()) {
				showSelected();
			}
		});
		btn_previous.addActionListener(e -> load(query, page - 1, null));
		btn_next.addActionListener(e -> load(query, page + 1, null));
		JPanel list = new JPanel(new BorderLayout());
		list.add(new JScrollPane(tbl_returns), BorderLayout.CENTER);
		list.add(Ui.row(btn_previous, lbl_page, btn_next), BorderLayout.SOUTH);

		JPanel info = new JPanel(new GridLayout(4, 4, 8, 4));
		info.add(Ui.bold("Khách hàng:"));
		info.add(lbl_customer);
		info.add(Ui.bold("Tiền:"));
		info.add(lbl_money);
		info.add(Ui.bold("Lí do:"));
		info.add(lbl_reason);
		info.add(Ui.bold("Tài khoản hoàn:"));
		info.add(lbl_bank);
		info.add(Ui.bold("Xử lí:"));
		info.add(lbl_decided);
		info.add(Ui.bold("Hoàn tiền:"));
		info.add(lbl_refundState);
		info.add(Ui.bold("Điểm tích lũy:"));
		info.add(lbl_points);
		info.add(new JLabel());
		info.add(lbl_note);

		Ui.alignRight(tbl_lines, 2, 3, 4);
		Ui.alignRight(tbl_exchange, 2, 3, 4, 5);
		JPanel tables = new JPanel(new GridLayout(1, 2, 6, 0));
		tables.add(Ui.titled("Hàng khách trả", new JScrollPane(tbl_lines)));
		tables.add(Ui.titled("Hàng khách nhận (đổi)", new JScrollPane(tbl_exchange)));

		btn_approve.addActionListener(e -> approveSelected());
		btn_reject.addActionListener(e -> rejectSelected());
		btn_print.addActionListener(e -> printSelected());
		btn_approve.setVisible(canDecide);
		btn_reject.setVisible(canDecide);

		JPanel detail = new JPanel(new BorderLayout(0, 6));
		detail.add(info, BorderLayout.NORTH);
		detail.add(tables, BorderLayout.CENTER);
		JPanel actions = new JPanel(new BorderLayout());
		actions.add(Ui.row(btn_print, btn_reject, btn_approve), BorderLayout.EAST);
		detail.add(actions, BorderLayout.SOUTH);

		JSplitPane split = new JSplitPane(JSplitPane.VERTICAL_SPLIT, Ui.titled("Danh sách đơn đổi trả", list),
				Ui.titled("Chi tiết đơn", detail));
		split.setResizeWeight(0.5);
		add(split, BorderLayout.CENTER);
		clearDetail();
	}

	// ======================================================================
	// Danh sách
	// ======================================================================

	private void search() {
		LocalDate from = Ui.localDate(date_from);
		LocalDate to = Ui.localDate(date_to);
		if (from != null && to != null && from.isAfter(to)) {
			Toasts.warning("Ngày bắt đầu phải trước hoặc bằng ngày kết thúc");
			return;
		}
		load(new ReturnQuery(txt_search.getText().trim(), TYPES[Math.max(0, cmb_type.getSelectedIndex())],
				STATUSES[Math.max(0, cmb_status.getSelectedIndex())],
				REFUND_STATUSES[Math.max(0, cmb_refund.getSelectedIndex())], from, to), 0, null);
	}

	/** @param selectId đơn cần chọn lại sau khi tải (nếu còn trong trang) */
	private void load(ReturnQuery newQuery, int newPage, String selectId) {
		guard.run(() -> api.searchReturns(newQuery, Math.max(0, newPage), PAGE_SIZE), result -> {
			query = newQuery;
			render(result, selectId);
			if (result.content().isEmpty() && newQuery != ReturnQuery.ALL) {
				Toasts.info("Không có đơn đổi trả nào khớp điều kiện lọc");
			}
		}, "Không thể tải danh sách đơn đổi trả: ");
	}

	private void render(PageResponse<ReturnOrderSummaryDto> result, String selectId) {
		orders = result.content();
		page = result.page();
		totalPages = result.totalPages();
		tblModel_returns.setRowCount(0);
		int selectRow = -1;
		for (ReturnOrderSummaryDto order : orders) {
			if (order.returnOrderId().equals(selectId)) {
				selectRow = tblModel_returns.getRowCount();
			}
			tblModel_returns.addRow(new Object[] { order.returnOrderId(), order.orderId(),
					Ui.format(order.createdAt()), order.type().displayName(), order.status().displayName(),
					order.customerName(), Ui.text(order.employeeName()), money(order.refund()),
					money(order.amountDue()), refundText(order.refundStatus()) });
		}
		lbl_page.setText(totalPages == 0 ? "0/0" : (page + 1) + "/" + totalPages);
		btn_previous.setEnabled(page > 0);
		btn_next.setEnabled(page + 1 < totalPages);
		clearDetail();
		Ui.select(tbl_returns, selectRow);
	}

	private ReturnOrderSummaryDto selectedSummary() {
		int row = tbl_returns.getSelectedRow();
		return row < 0 ? null : orders.get(tbl_returns.convertRowIndexToModel(row));
	}

	// ======================================================================
	// Chi tiết
	// ======================================================================

	private void showSelected() {
		ReturnOrderSummaryDto summary = selectedSummary();
		int request = ++detailRequest;
		if (summary == null) {
			clearDetail();
			return;
		}
		Background.run(() -> api.returnOrder(summary.returnOrderId()), order -> {
			if (request == detailRequest) {
				showDetail(order);
			}
		}, error -> {
			if (request == detailRequest) {
				Toasts.error("Không thể tải chi tiết đơn đổi trả: ", error);
			}
		});
	}

	private void showDetail(ReturnOrderDto order) {
		shown = order;
		lbl_customer.setText(order.customer().name() + " - " + Ui.text(order.customer().phoneNumber()));
		lbl_reason.setText(Ui.text(order.reason()));
		lbl_reason.setToolTipText(order.reason());
		lbl_decided.setText(order.decidedByName() == null ? "Chưa xử lí"
				: order.status().displayName() + " bởi " + order.decidedByName() + " lúc "
						+ Ui.format(order.decidedAt()));
		StringBuilder money = new StringBuilder();
		if (order.legacy()) {
			money.append("Hoàn ").append(Money.vnd(order.refund())).append(" (đơn hệ thống cũ)");
		} else {
			money.append("Trả ").append(Money.vnd(order.returnValue()));
			if (order.type() == ReturnType.EXCHANGE) {
				money.append(" / Đổi ").append(Money.vnd(order.exchangeValue()));
			}
			if (order.refund() > 0) {
				money.append(" → hoàn ").append(Money.vnd(order.refund()));
			}
			if (order.amountDue() > 0) {
				money.append(" → khách trả thêm ").append(Money.vnd(order.amountDue()));
				if (order.amountDuePaymentMethod() != null) {
					money.append(" (").append(order.amountDuePaymentMethod().displayName()).append(")");
				}
			}
		}
		lbl_money.setText(money.toString());
		BankAccount bank = order.bankAccount();
		lbl_bank.setText(bank == null ? "" : bank.accountHolder() + " - " + bank.accountNumber() + " - "
				+ bank.bankName());
		lbl_refundState.setText(refundDetail(order));
		lbl_points.setText(order.pointsChange() == 0 ? "0"
				: (order.pointsChange() > 0 ? "+" : "") + order.pointsChange());
		lbl_note.setText(order.legacy() && order.status() == ReturnStatus.PENDING
				? "Đơn hệ thống cũ thiếu thông tin: chỉ có thể từ chối và lập đơn mới."
				: "");

		tblModel_lines.setRowCount(0);
		for (ReturnLineDto line : order.lines()) {
			tblModel_lines.addRow(new Object[] { line.productId(), line.productName(), line.quantity(),
					line.restockQuantity(), Money.vnd(line.amount()) });
		}
		tblModel_exchange.setRowCount(0);
		for (ExchangeLineDto item : order.exchangeItems()) {
			tblModel_exchange.addRow(new Object[] { item.productId(), item.productName(), item.quantity(),
					Money.vnd(item.unitPrice()), Money.vnd(item.unitDiscount()), Money.vnd(item.lineTotal()) });
		}
		boolean pending = order.status() == ReturnStatus.PENDING;
		btn_approve.setEnabled(canDecide && pending && !order.legacy());
		btn_reject.setEnabled(canDecide && pending);
		btn_print.setEnabled(true);
	}

	private void clearDetail() {
		shown = null;
		for (JLabel label : new JLabel[] { lbl_customer, lbl_reason, lbl_decided, lbl_money, lbl_bank,
				lbl_refundState, lbl_points, lbl_note }) {
			label.setText("");
		}
		tblModel_lines.setRowCount(0);
		tblModel_exchange.setRowCount(0);
		btn_approve.setEnabled(false);
		btn_reject.setEnabled(false);
		btn_print.setEnabled(false);
	}

	// ======================================================================
	// Xác nhận, từ chối, in
	// ======================================================================

	private void approveSelected() {
		ReturnOrderDto order = shown;
		if (order == null || order.status() != ReturnStatus.PENDING) {
			return;
		}
		PaymentMethod paymentMethod = null;
		if (order.amountDue() > 0) {
			paymentMethod = askPaymentMethod(order);
			if (paymentMethod == null) {
				return;
			}
		}
		StringBuilder message = new StringBuilder("Xác nhận đơn ").append(order.returnOrderId()).append("?\n");
		int restock = order.lines().stream().mapToInt(ReturnLineDto::restockQuantity).sum();
		message.append("\n- Nhập lại kho ").append(restock).append(" sản phẩm còn nguyên vẹn");
		if (!order.exchangeItems().isEmpty()) {
			int given = order.exchangeItems().stream().mapToInt(ExchangeLineDto::quantity).sum();
			message.append("\n- Xuất kho ").append(given).append(" sản phẩm giao cho khách");
		}
		if (order.amountDue() > 0) {
			message.append("\n- Thu thêm ").append(Money.vnd(order.amountDue())).append(" (")
					.append(paymentMethod.displayName()).append(")");
		}
		if (order.refund() > 0) {
			message.append("\n- Chuyển ").append(Money.vnd(order.refund()))
					.append(" cho kế toán hoàn tiền (không chi tiền mặt tại quầy)");
		}
		if (JOptionPane.showConfirmDialog(this, message.toString(), "Xác nhận đơn đổi trả",
				JOptionPane.YES_NO_OPTION, JOptionPane.QUESTION_MESSAGE) != JOptionPane.YES_OPTION) {
			return;
		}
		PaymentMethod method = paymentMethod;
		// Tiền khách trả thêm vào ca đang mở của quầy máy này (máy chưa chọn quầy: quầy duy nhất đang mở ca).
		String registerId = order.amountDue() > 0 ? RegisterPreference.current() : null;
		guard.run(() -> api.approveReturn(order.returnOrderId(), method, registerId), approved -> {
			Toasts.success("Đã xác nhận đơn " + approved.returnOrderId());
			load(query, page, approved.returnOrderId());
		}, error -> {
			if (error instanceof ApiException failure && (failure.is(ApiErrorCode.CASH_SESSION_REQUIRED)
					|| failure.is(ApiErrorCode.REGISTER_REQUIRED))) {
				Toasts.warning(failure.getMessage() + " (mở ca hoặc chọn quầy ở thanh ca của màn hình Bán hàng)");
			} else {
				Toasts.error("Không thể xác nhận đơn: ", error);
			}
			load(query, page, order.returnOrderId());
		});
	}

	private PaymentMethod askPaymentMethod(ReturnOrderDto order) {
		Object[] options = { PaymentMethod.CASH.displayName(), PaymentMethod.ATM.displayName() };
		int choice = JOptionPane.showOptionDialog(this,
				"Khách đổi sang hàng đắt hơn, cần trả thêm " + Money.vnd(order.amountDue())
						+ ".\nKhách trả bằng hình thức nào?",
				"Thu tiền chênh lệch", JOptionPane.DEFAULT_OPTION, JOptionPane.QUESTION_MESSAGE, null, options,
				options[0]);
		return switch (choice) {
		case 0 -> PaymentMethod.CASH;
		case 1 -> PaymentMethod.ATM;
		default -> null;
		};
	}

	private void rejectSelected() {
		ReturnOrderDto order = shown;
		if (order == null || order.status() != ReturnStatus.PENDING) {
			return;
		}
		if (JOptionPane.showConfirmDialog(this,
				"Từ chối đơn " + order.returnOrderId() + "? Kho, điểm và tiền không thay đổi.",
				"Từ chối đơn đổi trả", JOptionPane.YES_NO_OPTION,
				JOptionPane.WARNING_MESSAGE) != JOptionPane.YES_OPTION) {
			return;
		}
		guard.run(() -> api.rejectReturn(order.returnOrderId()), rejected -> {
			Toasts.success("Đã từ chối đơn " + rejected.returnOrderId());
			load(query, page, rejected.returnOrderId());
		}, error -> {
			Toasts.error("Không thể từ chối đơn: ", error);
			load(query, page, order.returnOrderId());
		});
	}

	private void printSelected() {
		ReturnOrderDto order = shown;
		if (order == null) {
			return;
		}
		guard.run(() -> {
			Path file = ReturnPdfWriter.write(order);
			return BillPdfWriter.open(file) ? null : file;
		}, notOpened -> {
			if (notOpened != null) {
				Toasts.info("Đã lưu phiếu tại " + notOpened);
			}
		}, "Không thể xuất phiếu đổi trả: ");
	}

	// ======================================================================

	private static String money(double amount) {
		return amount > 0 ? Money.vnd(amount) : "";
	}

	private static String refundText(RefundStatus status) {
		return switch (status) {
		case PENDING -> "Chờ hoàn tiền";
		case REFUNDED -> "Đã hoàn tiền";
		case NONE -> "";
		};
	}

	private static String refundDetail(ReturnOrderDto order) {
		return switch (order.refundStatus()) {
		case PENDING -> "Chờ kế toán chuyển khoản, hạn " + Ui.format(order.refundDueAt());
		case REFUNDED -> "Đã chuyển khoản " + Ui.format(order.refundedAt()) + " (" + Ui.text(order.refundedByName())
				+ ", mã " + Ui.text(order.refundReference()) + ")";
		case NONE -> order.refund() > 0 ? "Mở khi đơn được xác nhận" : "Không";
		};
	}
}
