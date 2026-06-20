package ui;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.GridLayout;
import java.util.List;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.DefaultTableModel;

import com.formdev.flatlaf.FlatClientProperties;
import com.omegabook.client.api.OmegaBookApi;
import com.omegabook.client.print.Money;
import com.omegabook.client.session.ClientContext;
import com.omegabook.client.swing.Background;
import com.omegabook.client.swing.BusyGuard;
import com.omegabook.client.swing.FormDialog;
import com.omegabook.client.swing.Toasts;
import com.omegabook.client.swing.Ui;
import com.omegabook.common.dto.common.PageResponse;
import com.omegabook.common.dto.payables.SupplierBalanceDto;
import com.omegabook.common.dto.payables.SupplierPaymentRequest;
import com.omegabook.common.dto.payables.SupplierTransactionDto;
import com.omegabook.common.enums.Permission;
import com.omegabook.common.enums.SupplierPaymentMethod;

/**
 * Công nợ phải trả nhà cung cấp (toàn chuỗi): số dư, phần quá hạn theo hạn nợ của từng lần nhập hàng, sổ chi
 * tiết phát sinh. Kế toán ghi nhận thanh toán; cửa hàng trưởng chỉ xem.
 */
public final class SupplierPayable_GUI extends JPanel {

	private static final long serialVersionUID = 1L;
	private static final int PAGE_SIZE = 50;
	private static final Color OVERDUE = new Color(200, 40, 40);

	private final transient OmegaBookApi api = ClientContext.api();
	private final JTextField txt_search = new JTextField(16);
	private final JCheckBox chk_outstanding = new JCheckBox("Chỉ nhà cung cấp còn nợ", true);
	private final JButton btn_search = Ui.button("Lọc", "filter.svg");
	private final JButton btn_pay = Ui.primaryButton("Thanh toán", "check.svg");
	private final JLabel lbl_total = Ui.bold("");
	private final DefaultTableModel balanceModel = Ui.readOnlyModel("Mã NCC", "Nhà cung cấp", "Số ngày nợ",
			"Còn phải trả", "Quá hạn", "Hạn gần nhất");
	private final JTable balanceTable = Ui.table(balanceModel);

	private final JButton btn_previous = Ui.button(null, "prev.svg");
	private final JButton btn_next = Ui.button(null, "next.svg");
	private final JLabel lbl_page = new JLabel("0/0");
	private final JLabel lbl_supplier = Ui.bold("");
	private final DefaultTableModel ledgerModel = Ui.readOnlyModel("Thời gian", "Loại", "Chứng từ", "Phát sinh",
			"Số dư sau", "Hạn thanh toán", "Hình thức", "Mã giao dịch", "Người ghi", "Ghi chú");
	private final JTable ledgerTable = Ui.table(ledgerModel);

	private final transient BusyGuard guard = new BusyGuard(this, btn_search, btn_pay, btn_previous, btn_next);

	private transient List<SupplierBalanceDto> balances = List.of();
	private transient SupplierBalanceDto selected;
	private int page;
	private int totalPages;
	private int ledgerRequest;

	public SupplierPayable_GUI() {
		setLayout(new BorderLayout(0, 6));
		setBorder(BorderFactory.createEmptyBorder(6, 6, 6, 6));
		txt_search.putClientProperty(FlatClientProperties.PLACEHOLDER_TEXT, "Mã hoặc tên nhà cung cấp");
		txt_search.addActionListener(e -> loadBalances(null));
		btn_search.addActionListener(e -> loadBalances(null));
		chk_outstanding.addActionListener(e -> loadBalances(null));
		btn_pay.addActionListener(e -> pay());
		btn_pay.setToolTipText("Ghi nhận khoản đã chuyển khoản hoặc trả tiền mặt cho nhà cung cấp");
		btn_previous.addActionListener(e -> loadLedger(page - 1));
		btn_next.addActionListener(e -> loadLedger(page + 1));
		add(Ui.titled("Lọc", Ui.row(new JLabel("Tìm:"), txt_search, chk_outstanding, btn_search)), BorderLayout.NORTH);

		Ui.columnWidths(balanceTable, 100, 280, 90, 140, 140, 120);
		DefaultTableCellRenderer renderer = new DefaultTableCellRenderer() {
			private static final long serialVersionUID = 1L;

			@Override
			public Component getTableCellRendererComponent(JTable table, Object value, boolean isSelected,
					boolean hasFocus, int row, int column) {
				Component cell = super.getTableCellRendererComponent(table, value, isSelected, hasFocus, row, column);
				int modelRow = table.convertRowIndexToModel(row);
				boolean overdue = modelRow < balances.size() && balances.get(modelRow).overdueAmount() > 0;
				if (!isSelected) {
					cell.setForeground(overdue ? OVERDUE : table.getForeground());
				}
				setHorizontalAlignment(column >= 2 ? RIGHT : LEFT);
				return cell;
			}
		};
		for (int i = 0; i < balanceModel.getColumnCount(); i++) {
			balanceTable.getColumnModel().getColumn(i).setCellRenderer(renderer);
		}
		balanceTable.getSelectionModel().addListSelectionListener(e -> {
			if (!e.getValueIsAdjusting()) {
				selectSupplier();
			}
		});
		JPanel balanceFooter = new JPanel(new BorderLayout());
		balanceFooter.add(Ui.row(lbl_total), BorderLayout.WEST);
		if (ClientContext.can(Permission.PAYABLE_PAY)) {
			balanceFooter.add(Ui.row(btn_pay), BorderLayout.EAST);
		}
		JPanel balancePanel = new JPanel(new BorderLayout());
		balancePanel.add(new JScrollPane(balanceTable), BorderLayout.CENTER);
		balancePanel.add(balanceFooter, BorderLayout.SOUTH);

		Ui.alignRight(ledgerTable, 3, 4);
		Ui.columnWidths(ledgerTable, 130, 100, 150, 120, 120, 110, 110, 120, 140, 220);
		JPanel ledgerPanel = new JPanel(new BorderLayout());
		ledgerPanel.add(Ui.row(lbl_supplier), BorderLayout.NORTH);
		ledgerPanel.add(new JScrollPane(ledgerTable), BorderLayout.CENTER);
		ledgerPanel.add(Ui.row(btn_previous, lbl_page, btn_next), BorderLayout.SOUTH);

		JSplitPane split = new JSplitPane(JSplitPane.VERTICAL_SPLIT,
				Ui.titled("Công nợ nhà cung cấp (đỏ: có khoản quá hạn)", balancePanel),
				Ui.titled("Sổ chi tiết công nợ", ledgerPanel));
		split.setResizeWeight(0.45);
		add(split, BorderLayout.CENTER);
		showSupplier(null);
		loadBalances(null);
	}

	private void loadBalances(String selectId) {
		String search = txt_search.getText().trim();
		boolean outstanding = chk_outstanding.isSelected();
		guard.run(() -> api.payables(search.isEmpty() ? null : search, outstanding), result -> {
			balances = result;
			balanceModel.setRowCount(0);
			double total = 0;
			double overdue = 0;
			for (SupplierBalanceDto balance : result) {
				balanceModel.addRow(new Object[] { balance.supplierId(), balance.supplierName(),
						balance.paymentTermDays(), Money.vnd(balance.balance()),
						balance.overdueAmount() > 0 ? Money.vnd(balance.overdueAmount()) : "",
						Ui.format(balance.nextDueDate()) });
				total += balance.balance();
				overdue += balance.overdueAmount();
			}
			lbl_total.setText("Tổng phải trả " + Money.vnd(total) + " · quá hạn " + Money.vnd(overdue));
			showSupplier(null);
			if (selectId != null) {
				for (int i = 0; i < result.size(); i++) {
					if (result.get(i).supplierId().equals(selectId)) {
						int view = balanceTable.convertRowIndexToView(i);
						balanceTable.setRowSelectionInterval(view, view);
					}
				}
			}
		}, "Không tải được công nợ: ");
	}

	private void selectSupplier() {
		int row = balanceTable.getSelectedRow();
		showSupplier(row < 0 ? null : balances.get(balanceTable.convertRowIndexToModel(row)));
		if (selected != null) {
			loadLedger(0);
		}
	}

	private void showSupplier(SupplierBalanceDto balance) {
		selected = balance;
		ledgerModel.setRowCount(0);
		lbl_page.setText("0/0");
		btn_previous.setEnabled(false);
		btn_next.setEnabled(false);
		btn_pay.setEnabled(balance != null && balance.balance() > 0);
		if (balance == null) {
			lbl_supplier.setText("Chọn một nhà cung cấp để xem sổ chi tiết");
			return;
		}
		String due = balance.nextDueDate() == null ? "" : " · hạn gần nhất " + Ui.format(balance.nextDueDate());
		lbl_supplier.setText(balance.supplierName() + ": còn phải trả " + Money.vnd(balance.balance())
				+ (balance.overdueAmount() > 0 ? " · quá hạn " + Money.vnd(balance.overdueAmount()) : "") + due);
	}

	/** Sổ chi tiết tải riêng (không khoá các nút) và bỏ qua kết quả cũ khi đã chọn nhà cung cấp khác. */
	private void loadLedger(int newPage) {
		SupplierBalanceDto balance = selected;
		if (balance == null) {
			return;
		}
		int request = ++ledgerRequest;
		Background.run(() -> api.payableTransactions(balance.supplierId(), Math.max(0, newPage), PAGE_SIZE), result -> {
			if (request == ledgerRequest) {
				renderLedger(result);
			}
		}, error -> {
			if (request == ledgerRequest) {
				Toasts.error("Không tải được sổ chi tiết: ", error);
			}
		});
	}

	private void renderLedger(PageResponse<SupplierTransactionDto> result) {
		page = result.page();
		totalPages = result.totalPages();
		ledgerModel.setRowCount(0);
		for (SupplierTransactionDto tx : result.content()) {
			ledgerModel.addRow(new Object[] { Ui.format(tx.createdAt()), Ui.label(tx.type()), Ui.text(tx.referenceId()),
					(tx.amount() > 0 ? "+" : "") + Money.vnd(tx.amount()), Money.vnd(tx.balanceAfter()),
					Ui.format(tx.dueDate()), Ui.label(tx.method()), Ui.text(tx.paymentReference()),
					Ui.text(tx.employeeName()), Ui.text(tx.note()) });
		}
		lbl_page.setText(totalPages == 0 ? "0/0" : (page + 1) + "/" + totalPages);
		btn_previous.setEnabled(page > 0);
		btn_next.setEnabled(page + 1 < totalPages);
	}

	private void pay() {
		SupplierBalanceDto balance = selected;
		if (balance == null) {
			return;
		}
		double suggested = balance.overdueAmount() > 0 ? balance.overdueAmount() : balance.balance();
		JTextField txt_amount = new JTextField(String.format("%.0f", suggested), 14);
		JComboBox<SupplierPaymentMethod> cmb_method = Ui.enumCombo(false, SupplierPaymentMethod.values());
		JTextField txt_reference = new JTextField(16);
		JTextField txt_note = new JTextField(24);
		txt_reference.putClientProperty(FlatClientProperties.PLACEHOLDER_TEXT, "Mã giao dịch ngân hàng, số phiếu chi");
		JPanel form = new JPanel(new GridLayout(0, 2, 8, 6));
		form.add(new JLabel("Còn phải trả:"));
		form.add(Ui.bold(Money.vnd(balance.balance())));
		form.add(new JLabel("Quá hạn:"));
		form.add(new JLabel(Money.vnd(balance.overdueAmount())));
		form.add(new JLabel("Số tiền thanh toán:"));
		form.add(txt_amount);
		form.add(new JLabel("Hình thức:"));
		form.add(cmb_method);
		form.add(new JLabel("Mã giao dịch:"));
		form.add(txt_reference);
		form.add(new JLabel("Ghi chú:"));
		form.add(txt_note);
		SupplierTransactionDto paid = FormDialog.show(this, "Thanh toán cho " + balance.supplierName(), form,
				"Ghi nhận thanh toán", () -> {
					Double amount = Ui.amount(txt_amount);
					if (amount == null || amount <= 0) {
						return FormDialog.invalid(txt_amount, "Số tiền phải lớn hơn 0");
					}
					if (amount > balance.balance() + 0.005) {
						return FormDialog.invalid(txt_amount,
								"Số tiền vượt quá công nợ còn lại " + Money.vnd(balance.balance()));
					}
					SupplierPaymentMethod method = Ui.selected(cmb_method);
					String reference = txt_reference.getText().isBlank() ? null : txt_reference.getText().trim();
					if (method == SupplierPaymentMethod.BANK_TRANSFER && reference == null && !FormDialog.confirm(
							txt_reference, "Thiếu mã giao dịch", "Chuyển khoản nhưng chưa nhập mã giao dịch. Vẫn ghi nhận?")) {
						return null;
					}
					String note = txt_note.getText().isBlank() ? null : txt_note.getText().trim();
					SupplierPaymentRequest request = new SupplierPaymentRequest(amount, method, reference, note);
					return () -> api.paySupplier(balance.supplierId(), request);
				});
		if (paid != null) {
			Toasts.success("Đã ghi nhận thanh toán " + Money.vnd(-paid.amount()) + " cho " + balance.supplierName()
					+ ", còn nợ " + Money.vnd(paid.balanceAfter()));
			loadBalances(balance.supplierId());
		}
	}
}
