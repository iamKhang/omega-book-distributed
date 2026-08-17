package ui;

import com.omegabook.client.swing.ExcelChooser;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Toolkit;
import java.awt.datatransfer.StringSelection;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.UIManager;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.DefaultTableModel;

import com.omegabook.client.api.OmegaBookApi;
import com.omegabook.client.export.ExcelFiles;
import com.omegabook.client.export.ExcelTable;
import com.omegabook.client.print.Money;
import com.omegabook.client.session.ClientContext;
import com.omegabook.client.swing.BusyGuard;
import com.omegabook.client.swing.Toasts;
import com.omegabook.client.swing.Ui;
import com.omegabook.common.dto.common.PageResponse;
import com.omegabook.common.dto.returns.BankAccount;
import com.omegabook.common.dto.returns.RefundDto;
import com.omegabook.common.enums.RefundStatus;

/**
 * Hoàn tiền cho khách (chỉ kế toán). Đơn trả hàng hoặc đổi sang hàng rẻ hơn, sau khi được xác nhận, sinh
 * một khoản chờ hoàn tiền với hạn 7 ngày; kế toán chuyển khoản vào tài khoản khách để lại rồi ghi nhận mã
 * giao dịch. Khoản quá hạn được tô đỏ.
 */
public class RefundManagement_GUI extends JPanel {

	private static final long serialVersionUID = 2052170683425301967L;
	private static final int PAGE_SIZE = 50;
	private static final String[] STATUS_FILTER = { "Chờ hoàn tiền", "Đã hoàn tiền" };
	private static final RefundStatus[] STATUSES = { RefundStatus.PENDING, RefundStatus.REFUNDED };

	private final transient OmegaBookApi api = ClientContext.api();

	private final JComboBox<String> cmb_status = new JComboBox<>(STATUS_FILTER);
	private final JButton btn_refresh = Ui.button("Làm mới", "refresh.svg");
	private final JButton btn_previous = Ui.button(null, "prev.svg");
	private final JButton btn_next = Ui.button(null, "next.svg");
	private final JLabel lbl_page = new JLabel("0/0");
	private final JLabel lbl_summary = new JLabel();
	private final JButton btn_copyAccount = Ui.button("Sao chép số tài khoản", null);
	private final JButton btn_complete = Ui.primaryButton("Đã chuyển khoản", "check.svg");
	private final JButton btn_excel = Ui.button("Xuất Excel", "excel.svg");

	private final DefaultTableModel tblModel = Ui.readOnlyModel("Mã đơn", "Hóa đơn", "Khách hàng", "Số điện thoại",
			"Số tiền", "Ngân hàng", "Số tài khoản", "Chủ tài khoản", "Xác nhận lúc", "Hạn chót", "Hoàn lúc",
			"Người hoàn", "Mã giao dịch");
	private final JTable tbl_refunds = Ui.table(tblModel);

	private final transient BusyGuard guard = new BusyGuard(this, cmb_status, btn_refresh, btn_previous, btn_next,
			btn_copyAccount, btn_complete, btn_excel);

	private transient List<RefundDto> refunds = List.of();
	private int page;
	private int totalPages;

	public RefundManagement_GUI() {
		initComponents();
		load(0, null);
	}

	private void initComponents() {
		setLayout(new BorderLayout(0, 6));
		setBorder(BorderFactory.createEmptyBorder(6, 6, 6, 6));

		cmb_status.addActionListener(e -> load(0, null));
		btn_refresh.addActionListener(e -> load(page, null));
		add(Ui.titled("Hoàn tiền cho khách", Ui.row(new JLabel("Trạng thái:"), cmb_status, btn_refresh,
				lbl_summary)), BorderLayout.NORTH);

		Ui.columnWidths(tbl_refunds, 140, 130, 150, 100, 100, 110, 120, 150, 120, 120, 120, 120, 120);
		tbl_refunds.setAutoResizeMode(JTable.AUTO_RESIZE_OFF);
		tbl_refunds.setDefaultRenderer(Object.class, new OverdueRenderer());
		tbl_refunds.getSelectionModel().addListSelectionListener(e -> updateButtons());
		add(new JScrollPane(tbl_refunds), BorderLayout.CENTER);

		btn_previous.addActionListener(e -> load(page - 1, null));
		btn_next.addActionListener(e -> load(page + 1, null));
		btn_copyAccount.addActionListener(e -> copyAccountNumber());
		btn_complete.addActionListener(e -> completeSelected());
		btn_excel.addActionListener(e -> exportExcel());
		JPanel south = new JPanel(new BorderLayout());
		south.add(Ui.row(btn_previous, lbl_page, btn_next), BorderLayout.WEST);
		south.add(Ui.row(btn_excel, btn_copyAccount, btn_complete), BorderLayout.EAST);
		add(south, BorderLayout.SOUTH);
		updateButtons();
	}

	private RefundStatus status() {
		return STATUSES[Math.max(0, cmb_status.getSelectedIndex())];
	}

	private void load(int newPage, String selectId) {
		RefundStatus status = status();
		guard.run(() -> api.refunds(status, Math.max(0, newPage), PAGE_SIZE), result -> render(result, selectId),
				"Không thể tải danh sách hoàn tiền: ");
	}

	private void render(PageResponse<RefundDto> result, String selectId) {
		refunds = result.content();
		page = result.page();
		totalPages = result.totalPages();
		tblModel.setRowCount(0);
		int selectRow = -1;
		long overdue = 0;
		for (RefundDto refund : refunds) {
			if (refund.returnOrderId().equals(selectId)) {
				selectRow = tblModel.getRowCount();
			}
			if (refund.overdue()) {
				overdue++;
			}
			BankAccount bank = refund.bankAccount();
			tblModel.addRow(new Object[] { refund.returnOrderId(), refund.orderId(), refund.customerName(),
					refund.customerPhone(), Money.vnd(refund.amount()), bank == null ? "" : bank.bankName(),
					bank == null ? "" : bank.accountNumber(), bank == null ? "" : bank.accountHolder(),
					Ui.format(refund.approvedAt()), Ui.format(refund.dueAt()), Ui.format(refund.refundedAt()),
					Ui.text(refund.refundedByName()), Ui.text(refund.reference()) });
		}
		lbl_page.setText(totalPages == 0 ? "0/0" : (page + 1) + "/" + totalPages);
		btn_previous.setEnabled(page > 0);
		btn_next.setEnabled(page + 1 < totalPages);
		lbl_summary.setText(status() == RefundStatus.PENDING
				? result.totalElements() + " khoản chờ hoàn" + (overdue > 0 ? ", " + overdue + " khoản quá hạn trong trang" : "")
				: result.totalElements() + " khoản đã hoàn");
		Ui.select(tbl_refunds, selectRow);
		updateButtons();
	}

	private RefundDto selected() {
		int row = tbl_refunds.getSelectedRow();
		return row < 0 ? null : refunds.get(tbl_refunds.convertRowIndexToModel(row));
	}

	private void updateButtons() {
		RefundDto refund = selected();
		btn_complete.setEnabled(refund != null && refund.status() == RefundStatus.PENDING);
		btn_copyAccount.setEnabled(refund != null && refund.bankAccount() != null);
	}

	private void copyAccountNumber() {
		RefundDto refund = selected();
		if (refund == null || refund.bankAccount() == null) {
			return;
		}
		Toolkit.getDefaultToolkit().getSystemClipboard()
				.setContents(new StringSelection(refund.bankAccount().accountNumber()), null);
		Toasts.info("Đã sao chép số tài khoản " + refund.bankAccount().accountNumber());
	}

	private void completeSelected() {
		RefundDto refund = selected();
		if (refund == null || refund.status() != RefundStatus.PENDING) {
			return;
		}
		BankAccount bank = refund.bankAccount();
		String prompt = "Đã chuyển " + Money.vnd(refund.amount()) + " cho khách " + refund.customerName()
				+ (bank == null ? "" : "\n(" + bank.accountHolder() + " - " + bank.accountNumber() + " - "
						+ bank.bankName() + ")")
				+ "?\n\nNhập mã giao dịch chuyển khoản:";
		String reference = JOptionPane.showInputDialog(this, prompt, "Xác nhận đã hoàn tiền",
				JOptionPane.QUESTION_MESSAGE);
		if (reference == null) {
			return;
		}
		if (reference.isBlank()) {
			Toasts.warning("Vui lòng nhập mã giao dịch chuyển khoản");
			return;
		}
		guard.run(() -> api.completeRefund(refund.returnOrderId(), reference.trim()), done -> {
			Toasts.success("Đã ghi nhận hoàn tiền cho đơn " + done.returnOrderId());
			load(page, null);
		}, error -> {
			Toasts.error("Không thể ghi nhận hoàn tiền: ", error);
			load(page, refund.returnOrderId());
		});
	}

	/** Xuất danh sách đang xem (trạng thái đang chọn, mọi trang). */
	private void exportExcel() {
		Path file = ExcelChooser.chooseSaveFile(this,
				status() == RefundStatus.PENDING ? "ChoHoanTien.xlsx" : "DaHoanTien.xlsx");
		if (file == null) {
			return;
		}
		RefundStatus status = status();
		guard.run(() -> {
			List<RefundDto> all = new ArrayList<>();
			for (int p = 0; p < 1000; p++) {
				PageResponse<RefundDto> result = api.refunds(status, p, OmegaBookApi.MAX_PAGE_SIZE);
				all.addAll(result.content());
				if (!result.hasNext()) {
					break;
				}
			}
			excelTable(all, status).writeTo(file, LocalDateTime.now());
			return all.size();
		}, count -> Toasts.success("Đã xuất " + count + " khoản ra " + file.getFileName()),
				"Không thể xuất file Excel: ");
	}

	static ExcelTable excelTable(List<RefundDto> list, RefundStatus status) {
		List<List<Object>> rows = new ArrayList<>();
		for (RefundDto refund : list) {
			BankAccount bank = refund.bankAccount();
			rows.add(Arrays.asList(refund.returnOrderId(), refund.orderId(), refund.customerName(),
					refund.customerPhone(), refund.amount(), bank == null ? null : bank.bankName(),
					bank == null ? null : bank.accountNumber(), bank == null ? null : bank.accountHolder(),
					refund.approvedAt(), refund.dueAt(), refund.overdue() ? "Quá hạn" : "", refund.refundedAt(),
					refund.refundedByName(), refund.reference()));
		}
		return new ExcelTable(status == RefundStatus.PENDING ? "Khoản chờ hoàn tiền" : "Khoản đã hoàn tiền",
				List.of("Mã đơn đổi trả", "Mã hóa đơn", "Khách hàng", "Số điện thoại", "Số tiền", "Ngân hàng",
						"Số tài khoản", "Chủ tài khoản", "Xác nhận lúc", "Hạn chót", "Quá hạn", "Hoàn lúc",
						"Người hoàn", "Mã giao dịch"),
				rows);
	}

	/** Tô đỏ khoản chờ hoàn đã quá hạn 7 ngày. */
	private final class OverdueRenderer extends DefaultTableCellRenderer {

		private static final long serialVersionUID = 1L;

		@Override
		public Component getTableCellRendererComponent(JTable table, Object value, boolean isSelected,
				boolean hasFocus, int row, int column) {
			Component component = super.getTableCellRendererComponent(table, value, isSelected, hasFocus, row,
					column);
			int modelRow = table.convertRowIndexToModel(row);
			boolean overdue = modelRow < refunds.size() && refunds.get(modelRow).overdue();
			if (!isSelected) {
				Color red = UIManager.getColor("Actions.Red");
				component.setForeground(overdue ? (red == null ? Color.RED : red) : table.getForeground());
			}
			setHorizontalAlignment(column == 4 ? RIGHT : LEFT);
			return component;
		}
	}
}
