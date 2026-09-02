package ui;

import java.awt.BorderLayout;
import java.awt.GridLayout;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Date;
import java.util.List;

import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.table.DefaultTableModel;

import com.formdev.flatlaf.FlatClientProperties;
import com.omegabook.client.api.DocumentQuery;
import com.omegabook.client.print.BillPdfWriter;
import com.omegabook.client.print.CashPdfWriter;
import com.omegabook.client.print.Money;
import com.omegabook.client.session.ClientContext;
import com.omegabook.client.swing.Background;
import com.omegabook.client.swing.Choice;
import com.omegabook.client.swing.DocumentScreen;
import com.omegabook.client.swing.FormDialog;
import com.omegabook.client.swing.Toasts;
import com.omegabook.client.swing.Ui;
import com.omegabook.common.dto.cash.CashSessionSummaryDto;
import com.omegabook.common.dto.cash.CashTotalsDto;
import com.omegabook.common.dto.cash.DayCloseDto;
import com.omegabook.common.dto.cash.DayClosePreviewDto;
import com.omegabook.common.dto.cash.DayCloseRequest;
import com.omegabook.common.dto.common.PageResponse;
import com.omegabook.common.dto.inventory.StoreDto;
import com.omegabook.common.enums.Permission;
import com.toedter.calendar.JDateChooser;

/**
 * Kết toán ngày của cửa hàng: cộng các ca trong ngày, tiền mặt phải nộp, đối soát máy POS ngân hàng. Chỉ chốt
 * được khi mọi ca đã kết và chênh lệch đã được giải trình, xác nhận.
 */
public final class DayClose_GUI extends DocumentScreen<DayCloseDto> {

	private static final long serialVersionUID = 1L;
	private static final String[] SESSION_COLUMNS = { "Mã ca", "Quầy", "Thu ngân", "Trạng thái", "Mở lúc", "Kết lúc",
			"Tiền đếm", "Chênh lệch", "Xử lí chênh lệch" };
	private static final int[] SESSION_WIDTHS = { 140, 90, 160, 90, 120, 120, 120, 130, 150 };

	private final JButton btn_create = Ui.primaryButton("Kết toán ngày", "add.svg");
	private final JButton btn_preview = Ui.button("Xem số liệu ngày", "filter.svg");
	private final JButton btn_print = Ui.button("In phiếu", null);

	public DayClose_GUI() {
		btn_create.addActionListener(e -> create());
		btn_preview.addActionListener(e -> preview());
		btn_print.addActionListener(e -> print());
		build();
	}

	@Override
	protected String listTitle() {
		return "Danh sách phiếu kết toán ngày";
	}

	@Override
	protected Permission viewPermission() {
		return Permission.CASH_VIEW;
	}

	@Override
	protected boolean textSearch() {
		return false;
	}

	@Override
	protected String[] columns() {
		return new String[] { "Mã phiếu", "Ngày", "Cửa hàng", "Người lập", "Tiền mặt thu", "Thu ATM",
				"Chênh lệch các ca", "Tiền mặt phải nộp", "Lệch máy POS" };
	}

	@Override
	protected int[] rightAlignedColumns() {
		return new int[] { 4, 5, 6, 7, 8 };
	}

	@Override
	protected int[] columnWidths() {
		return new int[] { 150, 90, 150, 160, 120, 120, 130, 130, 120 };
	}

	@Override
	protected Object[] row(DayCloseDto item) {
		return new Object[] { item.dayCloseId(), Ui.format(item.businessDate()), item.storeName(),
				item.createdByName(), Money.vnd(item.totals().cashIn()), Money.vnd(item.totals().atmIn()),
				CashDialogs.varianceText(item.varianceTotal()), Money.vnd(item.cashToDeposit()),
				CashDialogs.varianceText(item.atmDifference()) };
	}

	@Override
	protected String idOf(DayCloseDto item) {
		return item.dayCloseId();
	}

	@Override
	protected PageResponse<DayCloseDto> search(DocumentQuery query, int page, int size) {
		return api.dayCloses(query.storeId(), query.from(), query.to(), page, size);
	}

	@Override
	protected DayCloseDto load(String id) {
		return api.dayClose(id);
	}

	@Override
	protected String[] infoFields() {
		return new String[] { "Cửa hàng", "Ngày làm việc", "Người lập", "Số hoá đơn", "Tiền mặt bán hàng",
				"Tiền mặt đổi hàng", "ATM bán hàng", "ATM đổi hàng", "Đã nộp giữa ca", "Tiền mặt phải nộp",
				"Tổng chênh lệch các ca", "Đối soát máy POS", "Ghi chú" };
	}

	@Override
	protected String[] detailColumns() {
		return SESSION_COLUMNS;
	}

	@Override
	protected int[] rightAlignedDetailColumns() {
		return new int[] { 6, 7 };
	}

	@Override
	protected int[] detailColumnWidths() {
		return SESSION_WIDTHS;
	}

	@Override
	protected void showDetail(DayCloseDto item) {
		CashTotalsDto totals = item.totals();
		info("Cửa hàng", item.storeName());
		info("Ngày làm việc", Ui.format(item.businessDate()));
		info("Người lập", item.createdByName() + " lúc " + Ui.format(item.createdAt()));
		info("Số hoá đơn", Integer.toString(totals.billCount()));
		info("Tiền mặt bán hàng", Money.vnd(totals.cashSales()));
		info("Tiền mặt đổi hàng", Money.vnd(totals.cashExchange()));
		info("ATM bán hàng", Money.vnd(totals.atmSales()));
		info("ATM đổi hàng", Money.vnd(totals.atmExchange()));
		info("Chuyển khoản PayOS", Money.vnd(totals.payosSales()));
		info("Ví MoMo", Money.vnd(totals.momoSales()));
		info("Đã nộp giữa ca", Money.vnd(totals.drops()));
		info("Tiền mặt phải nộp", Money.vnd(item.cashToDeposit()));
		info("Tổng chênh lệch các ca", CashDialogs.varianceText(item.varianceTotal()));
		info("Đối soát máy POS", Money.vnd(item.atmSettlement()) + " ("
				+ CashDialogs.varianceText(item.atmDifference()).toLowerCase() + " so với hệ thống)");
		info("Ghi chú", item.note());
		fillSessions(detailModel(), item.sessions());
	}

	static void fillSessions(DefaultTableModel model, List<CashSessionSummaryDto> sessions) {
		model.setRowCount(0);
		for (CashSessionSummaryDto session : sessions) {
			model.addRow(new Object[] { session.sessionId(), session.registerName(), session.openedByName(),
					Ui.label(session.status()), Ui.format(session.openedAt()), Ui.format(session.closedAt()),
					CashDialogs.money(session.counted()), CashDialogs.varianceText(session.variance()),
					CashSession_GUI.handling(session) });
		}
	}

	@Override
	protected List<JButton> actions() {
		return ClientContext.canAnywhere(Permission.CASH_MANAGE) ? List.of(btn_preview, btn_create, btn_print)
				: List.of(btn_preview, btn_print);
	}

	@Override
	protected void updateActions(DayCloseDto document) {
		btn_print.setEnabled(document != null);
	}

	// ---------------------------------------------------------------- xem số liệu, chốt ngày

	private void preview() {
		DayPanel panel = new DayPanel(Permission.CASH_VIEW, false);
		panel.load();
		JOptionPane.showMessageDialog(this, panel, "Số liệu kết toán ngày", JOptionPane.PLAIN_MESSAGE);
	}

	private void create() {
		DayPanel panel = new DayPanel(Permission.CASH_MANAGE, true);
		panel.load();
		DayCloseDto created = FormDialog.show(this, "Kết toán ngày", panel, "Chốt kết toán", panel::submit);
		if (created == null) {
			return;
		}
		Toasts.success("Đã kết toán ngày " + Ui.format(created.businessDate()) + " (" + created.dayCloseId() + ")");
		reloadFirstPage(created.dayCloseId());
		if (FormDialog.confirm(this, "In phiếu kết toán", "In phiếu kết toán ngày?")) {
			print(created);
		}
	}

	private void print() {
		if (shown() != null) {
			print(shown());
		}
	}

	private static void print(DayCloseDto dayClose) {
		Background.run(() -> {
			Path file = CashPdfWriter.write(dayClose);
			return BillPdfWriter.open(file) ? null : file;
		}, notOpened -> {
			if (notOpened != null) {
				Toasts.info("Đã lưu phiếu kết toán tại " + notOpened);
			}
		}, error -> Toasts.error("Không thể xuất phiếu kết toán: ", error));
	}

	/** Chọn cửa hàng, ngày; xem số liệu ngày và (khi chốt) nhập tổng tiền máy POS. */
	private final class DayPanel extends JPanel {

		private static final long serialVersionUID = 1L;

		private final JComboBox<Choice<String>> cmb_store = new JComboBox<>();
		private final JDateChooser date = Ui.dateChooser();
		private final JButton btn_load = Ui.button("Xem", "refresh.svg");
		private final JLabel lbl_cashSales = new JLabel();
		private final JLabel lbl_cashExchange = new JLabel();
		private final JLabel lbl_atm = new JLabel();
		private final JLabel lbl_drops = new JLabel();
		private final JLabel lbl_deposit = new JLabel();
		private final JLabel lbl_variance = new JLabel();
		private final JLabel lbl_blockers = new JLabel();
		private final DefaultTableModel sessions = Ui.readOnlyModel(SESSION_COLUMNS);
		private final JTextField txt_atm = new JTextField(14);
		private final JLabel lbl_atmDifference = new JLabel();
		private final JTextField txt_note = new JTextField(36);
		private final boolean closing;
		private transient DayClosePreviewDto preview;
		private int request;

		DayPanel(Permission permission, boolean closing) {
			super(new BorderLayout(0, 8));
			this.closing = closing;
			for (StoreDto store : stores()) {
				if (ClientContext.canAt(permission, store.storeId())) {
					cmb_store.addItem(new Choice<>(store.name(), store.storeId()));
				}
			}
			if (cmb_store.getItemCount() == 0) {
				for (String storeId : ClientContext.storesWith(permission)) {
					cmb_store.addItem(new Choice<>(storeId, storeId));
				}
			}
			Choice.select(cmb_store, ClientContext.homeStoreId());
			date.setDate(Date.from(LocalDate.now().atStartOfDay(ZoneId.systemDefault()).toInstant()));
			btn_load.addActionListener(e -> load());
			cmb_store.addActionListener(e -> load());
			date.addPropertyChangeListener("date", e -> load());

			JPanel totals = new JPanel(new GridLayout(0, 4, 8, 4));
			totals.add(Ui.bold("Tiền mặt bán hàng:"));
			totals.add(lbl_cashSales);
			totals.add(Ui.bold("Tiền mặt đổi hàng:"));
			totals.add(lbl_cashExchange);
			totals.add(Ui.bold("Thu ATM:"));
			totals.add(lbl_atm);
			totals.add(Ui.bold("Đã nộp giữa ca:"));
			totals.add(lbl_drops);
			totals.add(Ui.bold("Tiền mặt phải nộp:"));
			totals.add(lbl_deposit);
			totals.add(Ui.bold("Tổng chênh lệch các ca:"));
			totals.add(lbl_variance);

			JPanel north = new JPanel(new BorderLayout(0, 4));
			north.add(Ui.row(new JLabel("Cửa hàng:"), cmb_store, new JLabel("Ngày:"), date, btn_load),
					BorderLayout.NORTH);
			north.add(totals, BorderLayout.CENTER);
			add(north, BorderLayout.NORTH);

			JTable table = Ui.table(sessions);
			Ui.columnWidths(table, SESSION_WIDTHS);
			Ui.alignRight(table, 6, 7);
			JScrollPane scroll = new JScrollPane(table);
			scroll.setPreferredSize(new java.awt.Dimension(900, 200));
			add(Ui.titled("Các ca trong ngày", scroll), BorderLayout.CENTER);

			JPanel south = new JPanel(new BorderLayout(0, 4));
			lbl_blockers.putClientProperty(FlatClientProperties.STYLE, "foreground: $Actions.Red");
			south.add(lbl_blockers, BorderLayout.NORTH);
			if (closing) {
				south.add(Ui.row(new JLabel("Tổng tiền theo phiếu chốt máy POS ngân hàng:"), txt_atm,
						lbl_atmDifference), BorderLayout.CENTER);
				south.add(Ui.row(new JLabel("Ghi chú:"), txt_note), BorderLayout.SOUTH);
				txt_atm.getDocument().addDocumentListener(new javax.swing.event.DocumentListener() {
					@Override
					public void insertUpdate(javax.swing.event.DocumentEvent e) {
						updateAtmDifference();
					}

					@Override
					public void removeUpdate(javax.swing.event.DocumentEvent e) {
						updateAtmDifference();
					}

					@Override
					public void changedUpdate(javax.swing.event.DocumentEvent e) {
						updateAtmDifference();
					}
				});
			}
			add(south, BorderLayout.SOUTH);
		}

		void load() {
			String storeId = Choice.selected(cmb_store);
			LocalDate day = Ui.localDate(date);
			int current = ++request;
			preview = null;
			if (storeId == null || day == null) {
				render();
				return;
			}
			Background.run(() -> api.dayClosePreview(storeId, day), result -> {
				if (current == request) {
					preview = result;
					render();
				}
			}, error -> {
				if (current == request) {
					render();
					lbl_blockers.setText(Toasts.message(error));
				}
			});
		}

		private void render() {
			CashTotalsDto totals = preview == null ? null : preview.totals();
			lbl_cashSales.setText(totals == null ? "" : Money.vnd(totals.cashSales()) + " (" + totals.billCount()
					+ " hoá đơn)");
			lbl_cashExchange.setText(totals == null ? "" : Money.vnd(totals.cashExchange()));
			lbl_atm.setText(totals == null ? "" : Money.vnd(totals.atmIn()));
			lbl_drops.setText(totals == null ? "" : Money.vnd(totals.drops()));
			lbl_deposit.setText(preview == null ? "" : Money.vnd(preview.cashToDeposit()));
			lbl_variance.setText(preview == null ? "" : CashDialogs.varianceText(preview.varianceTotal()));
			fillSessions(sessions, preview == null ? List.of() : preview.sessions());
			if (preview == null) {
				lbl_blockers.setText("");
			} else if (preview.dayCloseId() != null) {
				lbl_blockers.setText("Ngày này đã kết toán: phiếu " + preview.dayCloseId());
			} else if (!preview.blockers().isEmpty()) {
				lbl_blockers.setText("<html>Chưa chốt được:<br>- " + String.join("<br>- ", preview.blockers().stream()
						.map(DayPanel::escape).toList()) + "</html>");
			} else {
				lbl_blockers.setText(closing ? "" : "Ngày này đã đủ điều kiện kết toán");
			}
			updateAtmDifference();
			java.awt.Window window = javax.swing.SwingUtilities.getWindowAncestor(this);
			if (window != null) {
				window.pack();
			}
		}

		private static String escape(String text) {
			return text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
		}

		private void updateAtmDifference() {
			Double atm = Ui.amount(txt_atm);
			if (!closing || preview == null || atm == null) {
				lbl_atmDifference.setText("");
				return;
			}
			lbl_atmDifference.setText(CashDialogs.varianceText(atm - preview.totals().atmIn()) + " so với hệ thống");
		}

		java.util.concurrent.Callable<DayCloseDto> submit() {
			String storeId = Choice.selected(cmb_store);
			LocalDate day = Ui.localDate(date);
			if (preview == null || !preview.storeId().equals(storeId) || !preview.businessDate().equals(day)) {
				FormDialog.error(this, "Vui lòng chờ tải xong số liệu ngày");
				return null;
			}
			if (preview.dayCloseId() != null) {
				FormDialog.error(this, "Ngày này đã kết toán: phiếu " + preview.dayCloseId());
				return null;
			}
			if (!preview.blockers().isEmpty()) {
				FormDialog.error(this, "Chưa chốt được ngày này:\n- " + String.join("\n- ", preview.blockers()));
				return null;
			}
			Double atm = Ui.amount(txt_atm);
			if (atm == null || atm < 0) {
				return FormDialog.invalid(txt_atm, "Vui lòng nhập tổng tiền theo phiếu chốt máy POS (0 nếu không có)");
			}
			String note = txt_note.getText().trim();
			if (!FormDialog.confirm(this, "Kết toán ngày", "Chốt kết toán ngày " + Ui.format(day) + "?\n"
					+ "Sau khi chốt không mở thêm ca trong ngày này được.")) {
				return null;
			}
			DayCloseRequest request = new DayCloseRequest(storeId, day, atm, note.isEmpty() ? null : note);
			return () -> api.createDayClose(request);
		}
	}
}
