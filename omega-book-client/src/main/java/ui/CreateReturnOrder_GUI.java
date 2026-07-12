package ui;

import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.GridLayout;
import java.awt.Insets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import javax.swing.BorderFactory;
import javax.swing.ButtonGroup;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JRadioButton;
import javax.swing.JScrollPane;
import javax.swing.JSpinner;
import javax.swing.JSplitPane;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.SpinnerNumberModel;
import javax.swing.event.TableModelEvent;
import javax.swing.table.DefaultTableModel;

import com.formdev.flatlaf.FlatClientProperties;
import com.omegabook.client.api.OmegaBookApi;
import com.omegabook.client.print.Money;
import com.omegabook.client.session.ClientContext;
import com.omegabook.client.swing.Background;
import com.omegabook.client.swing.BusyGuard;
import com.omegabook.client.swing.Toasts;
import com.omegabook.client.swing.Ui;
import com.omegabook.common.dto.returns.BankAccount;
import com.omegabook.common.dto.returns.ExchangeLineDto;
import com.omegabook.common.dto.returns.ReturnLineRequest;
import com.omegabook.common.dto.returns.ReturnOrderDto;
import com.omegabook.common.dto.returns.ReturnQuoteDto;
import com.omegabook.common.dto.returns.ReturnQuoteRequest;
import com.omegabook.common.dto.returns.ReturnRequest;
import com.omegabook.common.dto.returns.ReturnableBillDto;
import com.omegabook.common.dto.returns.ReturnableLineDto;
import com.omegabook.common.dto.sales.CartItem;
import com.omegabook.common.enums.ReturnType;

/**
 * Lập đơn đổi trả qua REST API (đơn ở trạng thái chờ xác nhận).
 * <ul>
 * <li>Nhập mã hóa đơn: server cho biết hạn đổi trả (7 ngày) và số lượng còn được đổi trả của từng sản
 * phẩm. Một hóa đơn đổi trả được nhiều lần.</li>
 * <li>Nhập số lượng trả và số lượng còn nguyên vẹn (được nhập lại kho khi đơn được xác nhận).</li>
 * <li>Đổi hàng: chọn sản phẩm khách nhận (có thể khác sản phẩm đã mua). Đắt hơn thì khách trả thêm khi
 * xác nhận, rẻ hơn thì được hoàn phần chênh lệch.</li>
 * <li>Tiền hoàn do server tính theo số khách thực trả và chỉ chuyển khoản (kế toán), nên phải nhập tài
 * khoản ngân hàng của khách. Nhân viên không chi tiền mặt từ két.</li>
 * <li>Hàng mua theo khuyến mãi không đổi trả: chỉ được đổi hàng lỗi lấy đúng sản phẩm đó, cùng số lượng. Màn hình
 * tự thêm hàng đổi tương ứng, chuyển sang "Đổi hàng" và không nhập lại kho bán được.</li>
 * </ul>
 *
 * @author Như Tâm
 */
public class CreateReturnOrder_GUI extends JPanel {

	private static final long serialVersionUID = 4171640098232227453L;
	private static final int COL_QUANTITY = 7;
	private static final int COL_RESTOCK = 8;

	private final transient OmegaBookApi api = ClientContext.api();

	private final JTextField txt_orderID = new JTextField(16);
	private final JButton btn_find = Ui.button("Tìm hóa đơn", "filter.svg");
	private final JLabel lbl_orderAt = new JLabel();
	private final JLabel lbl_customer = new JLabel();
	private final JLabel lbl_totalDue = new JLabel();
	private final JLabel lbl_deadline = new JLabel();
	private final JLabel lbl_state = new JLabel();

	private final ReturnLinesModel tblModel_lines = new ReturnLinesModel();
	private final JTable tbl_lines = Ui.table(tblModel_lines);

	private final JRadioButton rdb_refund = new JRadioButton("Trả hàng (hoàn tiền)", true);
	private final JRadioButton rdb_exchange = new JRadioButton("Đổi hàng");
	private final JTextField txt_exchangeProduct = new JTextField(12);
	private final JSpinner spn_exchangeQuantity = new JSpinner(new SpinnerNumberModel(1, 1, 999, 1));
	private final JButton btn_addExchange = Ui.button("Thêm", "add.svg");
	private final JButton btn_removeExchange = Ui.button("Bỏ dòng", "close.svg");
	private final DefaultTableModel tblModel_exchange = Ui.readOnlyModel("Mã sản phẩm", "Tên sản phẩm", "Số lượng",
			"Đơn giá", "Giảm/SP", "Thành tiền");
	private final JTable tbl_exchange = Ui.table(tblModel_exchange);

	private final JTextArea txt_reason = new JTextArea(3, 20);
	private final JTextField txt_bankName = new JTextField(14);
	private final JTextField txt_accountNumber = new JTextField(14);
	private final JTextField txt_accountHolder = new JTextField(14);
	private final JLabel lbl_bankHint = new JLabel();

	private final JLabel lbl_returnValue = new JLabel();
	private final JLabel lbl_exchangeValue = new JLabel();
	private final JLabel lbl_refund = new JLabel();
	private final JLabel lbl_amountDue = new JLabel();

	private final JButton btn_create = Ui.primaryButton("Tạo đơn đổi trả", "add.svg");
	private final JButton btn_clear = Ui.button("Làm mới", "clear.svg");

	private final transient BusyGuard guard = new BusyGuard(this, btn_find, btn_addExchange, btn_removeExchange,
			btn_create, btn_clear);

	private transient ReturnableBillDto bill;
	/** Hàng khách nhận khi đổi: mã sản phẩm → số lượng. */
	private final transient Map<String, Integer> exchange = new LinkedHashMap<>();
	/** Hàng đổi 1-1 cho dòng hàng khuyến mãi bị lỗi: mã sản phẩm → số lượng (theo số lượng trả). */
	private transient Map<String, Integer> defectSwaps = Map.of();
	private transient ReturnQuoteDto quote;
	private int quoteRequest;
	private boolean updatingTable;

	public CreateReturnOrder_GUI() {
		initComponents();
		showBill(null);
	}

	// ======================================================================
	// Giao diện
	// ======================================================================

	private void initComponents() {
		setLayout(new BorderLayout(0, 6));
		setBorder(BorderFactory.createEmptyBorder(6, 6, 6, 6));

		txt_orderID.putClientProperty(FlatClientProperties.PLACEHOLDER_TEXT, "Mã hóa đơn (HD...)");
		txt_orderID.addActionListener(e -> findBill());
		btn_find.addActionListener(e -> findBill());
		JPanel billInfo = new JPanel(new GridLayout(2, 6, 8, 4));
		billInfo.add(Ui.bold("Ngày mua:"));
		billInfo.add(lbl_orderAt);
		billInfo.add(Ui.bold("Khách hàng:"));
		billInfo.add(lbl_customer);
		billInfo.add(Ui.bold("Khách đã trả:"));
		billInfo.add(lbl_totalDue);
		billInfo.add(Ui.bold("Hạn đổi trả:"));
		billInfo.add(lbl_deadline);
		billInfo.add(Ui.bold("Tình trạng:"));
		billInfo.add(lbl_state);
		JPanel north = new JPanel(new BorderLayout());
		north.add(Ui.row(new JLabel("Hóa đơn:"), txt_orderID, btn_find), BorderLayout.NORTH);
		north.add(billInfo, BorderLayout.CENTER);
		add(Ui.titled("Hóa đơn cần đổi trả", north), BorderLayout.NORTH);

		Ui.alignRight(tbl_lines, 2, 3, 4, 5, 6);
		Ui.columnWidths(tbl_lines, 100, 240, 60, 80, 60, 100, 100, 70, 100, 240);
		tbl_lines.putClientProperty("terminateEditOnFocusLost", Boolean.TRUE);
		tblModel_lines.addTableModelListener(this::onLineEdited);
		JLabel linesHint = new JLabel("<html>Nhập \"SL trả\" cho sản phẩm khách mang lại; \"Nhập lại kho\" là số "
				+ "còn nguyên vẹn (hàng lỗi/hỏng để 0).<br>Dòng \"chỉ đổi hàng lỗi\" là hàng khuyến mãi không đổi "
				+ "trả: chỉ đổi đúng sản phẩm đó, cùng số lượng (tự thêm vào hàng đổi), không hoàn tiền.</html>");
		JPanel lines = new JPanel(new BorderLayout(0, 4));
		lines.add(new JScrollPane(tbl_lines), BorderLayout.CENTER);
		lines.add(linesHint, BorderLayout.SOUTH);

		ButtonGroup typeGroup = new ButtonGroup();
		typeGroup.add(rdb_refund);
		typeGroup.add(rdb_exchange);
		rdb_refund.addActionListener(e -> onTypeChanged());
		rdb_exchange.addActionListener(e -> onTypeChanged());
		txt_exchangeProduct.putClientProperty(FlatClientProperties.PLACEHOLDER_TEXT, "Mã sản phẩm");
		txt_exchangeProduct.addActionListener(e -> addExchangeItem());
		btn_addExchange.addActionListener(e -> addExchangeItem());
		btn_removeExchange.addActionListener(e -> removeExchangeItem());
		Ui.alignRight(tbl_exchange, 2, 3, 4, 5);
		Ui.columnWidths(tbl_exchange, 100, 240, 60, 100, 90, 110);
		JPanel exchangePanel = new JPanel(new BorderLayout(0, 4));
		exchangePanel.add(Ui.row(new JLabel("Sản phẩm khách nhận:"), txt_exchangeProduct, new JLabel("SL:"),
				spn_exchangeQuantity, btn_addExchange, btn_removeExchange), BorderLayout.NORTH);
		JScrollPane exchangeScroll = new JScrollPane(tbl_exchange);
		exchangeScroll.setPreferredSize(new Dimension(400, 120));
		exchangePanel.add(exchangeScroll, BorderLayout.CENTER);

		JPanel center = new JPanel(new BorderLayout(0, 6));
		center.add(Ui.titled("Sản phẩm trong hóa đơn", lines), BorderLayout.CENTER);
		JPanel typeAndExchange = new JPanel(new BorderLayout());
		typeAndExchange.add(Ui.row(Ui.bold("Loại đơn:"), rdb_refund, rdb_exchange), BorderLayout.NORTH);
		typeAndExchange.add(exchangePanel, BorderLayout.CENTER);
		center.add(Ui.titled("Hình thức", typeAndExchange), BorderLayout.SOUTH);

		JSplitPane split = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, center, sidePanel());
		split.setResizeWeight(0.7);
		add(split, BorderLayout.CENTER);

		btn_create.addActionListener(e -> createReturn());
		btn_clear.addActionListener(e -> {
			txt_orderID.setText("");
			showBill(null);
		});
		JPanel actions = new JPanel(new BorderLayout());
		actions.add(Ui.row(btn_clear, btn_create), BorderLayout.EAST);
		add(actions, BorderLayout.SOUTH);
	}

	private JPanel sidePanel() {
		txt_reason.setLineWrap(true);
		txt_reason.setWrapStyleWord(true);

		JPanel bank = new JPanel(new GridBagLayout());
		addField(bank, 0, "Ngân hàng:", txt_bankName);
		addField(bank, 1, "Số tài khoản:", txt_accountNumber);
		addField(bank, 2, "Chủ tài khoản:", txt_accountHolder);
		GridBagConstraints hint = new GridBagConstraints();
		hint.gridx = 0;
		hint.gridy = 3;
		hint.gridwidth = 2;
		hint.anchor = GridBagConstraints.WEST;
		hint.insets = new Insets(4, 2, 2, 2);
		bank.add(lbl_bankHint, hint);
		txt_accountHolder.putClientProperty(FlatClientProperties.PLACEHOLDER_TEXT, "VD: NGUYEN VAN A");

		JPanel summary = new JPanel(new GridLayout(4, 2, 8, 6));
		summary.add(new JLabel("Tiền hàng trả:"));
		summary.add(lbl_returnValue);
		summary.add(new JLabel("Tiền hàng đổi:"));
		summary.add(lbl_exchangeValue);
		summary.add(Ui.bold("Hoàn cho khách:"));
		summary.add(lbl_refund);
		summary.add(Ui.bold("Khách trả thêm:"));
		summary.add(lbl_amountDue);
		for (JLabel label : new JLabel[] { lbl_returnValue, lbl_exchangeValue, lbl_refund, lbl_amountDue }) {
			label.setHorizontalAlignment(JLabel.RIGHT);
		}

		JPanel side = new JPanel();
		side.setLayout(new BorderLayout(0, 6));
		JPanel stack = new JPanel(new BorderLayout(0, 6));
		stack.add(Ui.titled("Lí do đổi trả", new JScrollPane(txt_reason)), BorderLayout.NORTH);
		stack.add(Ui.titled("Tài khoản nhận tiền hoàn", bank), BorderLayout.CENTER);
		stack.add(Ui.titled("Tạm tính", summary), BorderLayout.SOUTH);
		side.add(stack, BorderLayout.NORTH);
		return side;
	}

	private static void addField(JPanel panel, int row, String label, JTextField field) {
		GridBagConstraints left = new GridBagConstraints();
		left.gridx = 0;
		left.gridy = row;
		left.anchor = GridBagConstraints.WEST;
		left.insets = new Insets(2, 2, 2, 6);
		panel.add(new JLabel(label), left);
		GridBagConstraints right = new GridBagConstraints();
		right.gridx = 1;
		right.gridy = row;
		right.weightx = 1;
		right.fill = GridBagConstraints.HORIZONTAL;
		right.insets = new Insets(2, 2, 2, 2);
		panel.add(field, right);
	}

	// ======================================================================
	// Hóa đơn
	// ======================================================================

	private void findBill() {
		String orderId = txt_orderID.getText().trim();
		if (orderId.isEmpty()) {
			Toasts.warning("Vui lòng nhập mã hóa đơn");
			return;
		}
		guard.run(() -> api.returnableBill(orderId), this::showBill, "Không thể tải hóa đơn: ");
	}

	private void showBill(ReturnableBillDto loaded) {
		bill = loaded;
		exchange.clear();
		defectSwaps = Map.of();
		quote = null;
		quoteRequest++;
		txt_reason.setText("");
		txt_bankName.setText("");
		txt_accountNumber.setText("");
		txt_accountHolder.setText("");
		rdb_refund.setSelected(true);
		tblModel_lines.setBill(loaded);
		if (loaded == null) {
			for (JLabel label : new JLabel[] { lbl_orderAt, lbl_customer, lbl_totalDue, lbl_deadline, lbl_state }) {
				label.setText("");
			}
		} else {
			lbl_orderAt.setText(Ui.format(loaded.orderAt()));
			lbl_customer.setText(loaded.customer().name() + " - " + Ui.text(loaded.customer().phoneNumber()));
			lbl_totalDue.setText(Money.vnd(loaded.totalDue()));
			lbl_deadline.setText(Ui.format(loaded.returnDeadline()));
			lbl_state.setText(loaded.returnable() ? "Còn được đổi trả" : loaded.notReturnableReason());
			lbl_state.putClientProperty(FlatClientProperties.STYLE,
					loaded.returnable() ? "foreground: $Actions.Green" : "foreground: $Actions.Red");
			if (!loaded.returnable()) {
				Toasts.warning(loaded.notReturnableReason());
			}
		}
		onTypeChanged();
		renderQuote();
	}

	// ======================================================================
	// Sản phẩm trả, hàng đổi
	// ======================================================================

	private void onLineEdited(TableModelEvent event) {
		if (updatingTable || event.getType() != TableModelEvent.UPDATE || event.getFirstRow() < 0) {
			return;
		}
		updatingTable = true;
		try {
			for (int row = event.getFirstRow(); row <= event.getLastRow() && row < tblModel_lines.getRowCount();
					row++) {
				tblModel_lines.normalize(row, event.getColumn());
			}
		} finally {
			updatingTable = false;
		}
		defectSwaps = tblModel_lines.defectSwaps();
		if (!defectSwaps.isEmpty() && !rdb_exchange.isSelected()) {
			rdb_exchange.setSelected(true);
			Toasts.info("Hàng khuyến mãi không đổi trả: chỉ được đổi hàng lỗi lấy đúng sản phẩm đó");
		}
		onTypeChanged();
	}

	private void onTypeChanged() {
		boolean exchanging = rdb_exchange.isSelected();
		boolean editable = bill != null && bill.returnable();
		for (var component : new java.awt.Component[] { txt_exchangeProduct, spn_exchangeQuantity, btn_addExchange,
				btn_removeExchange, tbl_exchange }) {
			component.setEnabled(exchanging && editable);
		}
		rdb_refund.setEnabled(editable && defectSwaps.isEmpty());
		rdb_exchange.setEnabled(editable);
		tbl_lines.setEnabled(editable);
		btn_create.setEnabled(editable);
		if (!exchanging && !exchange.isEmpty()) {
			exchange.clear();
		}
		requestQuote();
	}

	private void addExchangeItem() {
		String productId = txt_exchangeProduct.getText().trim();
		if (productId.isEmpty()) {
			Toasts.warning("Vui lòng nhập mã sản phẩm khách nhận");
			return;
		}
		List<ReturnLineRequest> lines = tblModel_lines.selectedLines();
		if (lines.isEmpty()) {
			Toasts.warning("Hãy chọn sản phẩm khách trả trước");
			return;
		}
		if (defectSwaps.containsKey(productId)) {
			Toasts.warning("Sản phẩm " + productId + " đang được đổi 1-1 cho hàng lỗi, số lượng theo \"SL trả\"");
			return;
		}
		int quantity = (Integer) spn_exchangeQuantity.getValue();
		Map<String, Integer> candidate = new LinkedHashMap<>(exchange);
		candidate.merge(productId, quantity, Integer::sum);
		ReturnQuoteRequest request = new ReturnQuoteRequest(bill.orderId(), ReturnType.EXCHANGE, lines,
				cartItems(withSwaps(candidate)));
		int request_ = ++quoteRequest;
		// Thêm hàng đổi chỉ khi server tính được giá (sản phẩm tồn tại, đủ tồn kho).
		guard.run(() -> api.quoteReturn(request), result -> {
			exchange.clear();
			exchange.putAll(candidate);
			txt_exchangeProduct.setText("");
			spn_exchangeQuantity.setValue(1);
			if (request_ == quoteRequest) {
				quote = result;
				renderQuote();
			}
		}, "Không thể thêm sản phẩm đổi: ");
	}

	private void removeExchangeItem() {
		int row = tbl_exchange.getSelectedRow();
		if (row < 0 || quote == null || row >= quote.exchangeItems().size()) {
			Toasts.info("Chọn dòng hàng đổi cần bỏ");
			return;
		}
		String productId = quote.exchangeItems().get(tbl_exchange.convertRowIndexToModel(row)).productId();
		if (!exchange.containsKey(productId)) {
			Toasts.info("Hàng đổi 1-1 cho sản phẩm lỗi: đặt \"SL trả\" về 0 để bỏ");
			return;
		}
		exchange.remove(productId);
		requestQuote();
	}

	/** Hàng khách nhận: hàng đổi 1-1 cho hàng khuyến mãi lỗi, rồi hàng chọn thêm. */
	private Map<String, Integer> withSwaps(Map<String, Integer> chosen) {
		Map<String, Integer> all = new LinkedHashMap<>(defectSwaps);
		chosen.forEach((productId, quantity) -> all.merge(productId, quantity, Integer::sum));
		return all;
	}

	private static List<CartItem> cartItems(Map<String, Integer> items) {
		List<CartItem> result = new ArrayList<>();
		items.forEach((productId, quantity) -> result.add(new CartItem(productId, quantity)));
		return result;
	}

	private ReturnType type() {
		return rdb_exchange.isSelected() ? ReturnType.EXCHANGE : ReturnType.REFUND;
	}

	// ======================================================================
	// Tính tiền (server), tạo đơn
	// ======================================================================

	/** Tính lại tiền trên server; kết quả của lần gọi cũ hơn bị bỏ qua. */
	private void requestQuote() {
		int request = ++quoteRequest;
		List<ReturnLineRequest> lines = tblModel_lines.selectedLines();
		Map<String, Integer> received = withSwaps(exchange);
		if (bill == null || !bill.returnable() || lines.isEmpty()
				|| (type() == ReturnType.EXCHANGE && received.isEmpty())) {
			quote = null;
			renderQuote();
			return;
		}
		ReturnQuoteRequest quoteRequest_ = new ReturnQuoteRequest(bill.orderId(), type(), lines,
				type() == ReturnType.EXCHANGE ? cartItems(received) : List.of());
		Background.run(() -> api.quoteReturn(quoteRequest_), result -> {
			if (request == quoteRequest) {
				quote = result;
				renderQuote();
			}
		}, error -> {
			if (request == quoteRequest) {
				quote = null;
				renderQuote();
				Toasts.error(null, error);
			}
		});
	}

	private void renderQuote() {
		tblModel_exchange.setRowCount(0);
		if (quote != null) {
			for (ExchangeLineDto item : quote.exchangeItems()) {
				tblModel_exchange.addRow(new Object[] { item.productId(), item.productName(), item.quantity(),
						Money.vnd(item.unitPrice()), Money.vnd(item.unitDiscount()), Money.vnd(item.lineTotal()) });
			}
		}
		lbl_returnValue.setText(quote == null ? "" : Money.vnd(quote.returnValue()));
		lbl_exchangeValue.setText(quote == null ? "" : Money.vnd(quote.exchangeValue()));
		lbl_refund.setText(quote == null ? "" : Money.vnd(quote.refund()));
		lbl_amountDue.setText(quote == null ? "" : Money.vnd(quote.amountDue()));
		boolean needsBank = quote != null && quote.refund() > 0;
		txt_bankName.setEnabled(needsBank);
		txt_accountNumber.setEnabled(needsBank);
		txt_accountHolder.setEnabled(needsBank);
		lbl_bankHint.setText(needsBank ? "Kế toán chuyển khoản trong 7 ngày sau khi đơn được xác nhận."
				: "Chỉ cần khi có tiền hoàn cho khách.");
	}

	private void createReturn() {
		if (bill == null) {
			Toasts.warning("Vui lòng tìm hóa đơn cần đổi trả");
			return;
		}
		List<ReturnLineRequest> lines = tblModel_lines.selectedLines();
		if (lines.isEmpty()) {
			Toasts.warning("Chưa nhập số lượng sản phẩm khách trả");
			return;
		}
		Map<String, Integer> received = withSwaps(exchange);
		if (type() == ReturnType.EXCHANGE && received.isEmpty()) {
			Toasts.warning("Vui lòng chọn sản phẩm khách nhận khi đổi hàng");
			return;
		}
		String reason = txt_reason.getText().trim();
		if (reason.isEmpty()) {
			Toasts.warning("Vui lòng nhập lí do đổi trả");
			txt_reason.requestFocusInWindow();
			return;
		}
		BankAccount bank = null;
		if (quote != null && quote.refund() > 0) {
			bank = new BankAccount(txt_bankName.getText().trim(), txt_accountNumber.getText().replaceAll("\\s", ""),
					txt_accountHolder.getText().trim());
			if (bank.bankName().isEmpty() || bank.accountNumber().isEmpty() || bank.accountHolder().isEmpty()) {
				Toasts.warning("Vui lòng nhập đủ tài khoản ngân hàng của khách để nhận tiền hoàn");
				return;
			}
		}
		ReturnRequest request = new ReturnRequest(bill.orderId(), type(), reason, lines,
				type() == ReturnType.EXCHANGE ? cartItems(received) : List.of(), bank);
		String orderId = bill.orderId();
		guard.run(() -> api.createReturn(request), created -> {
			showCreated(created);
			txt_orderID.setText(orderId);
			findBill();
		}, "Không thể tạo đơn đổi trả: ");
	}

	private void showCreated(ReturnOrderDto created) {
		StringBuilder message = new StringBuilder("Đã tạo đơn ").append(created.returnOrderId())
				.append(", đang chờ xác nhận.");
		if (created.refund() > 0) {
			message.append("\nKhách được hoàn ").append(Money.vnd(created.refund()))
					.append(" qua chuyển khoản (kế toán xử lí trong 7 ngày sau khi đơn được xác nhận).");
		}
		if (created.amountDue() > 0) {
			message.append("\nKhách cần trả thêm ").append(Money.vnd(created.amountDue()))
					.append(" khi xác nhận đơn.");
		}
		message.append("\nXác nhận đơn tại \"Đổi trả > Quản lí đơn đổi trả\".");
		JOptionPane.showMessageDialog(this, message.toString(), "Tạo đơn đổi trả", JOptionPane.INFORMATION_MESSAGE);
	}

	// ======================================================================
	// Bảng sản phẩm trong hóa đơn
	// ======================================================================

	/** Sản phẩm trong hóa đơn; chỉ hai cột số lượng trả và số lượng nhập lại kho được sửa. */
	private static final class ReturnLinesModel extends DefaultTableModel {

		private static final long serialVersionUID = 1L;
		private transient List<ReturnableLineDto> lines = List.of();
		/** Số lượng trả trước lần sửa gần nhất, để biết "nhập lại kho" có đang bằng số lượng trả không. */
		private int[] previousQuantities = new int[0];
		private boolean editable;

		ReturnLinesModel() {
			super(new String[] { "Mã sản phẩm", "Tên sản phẩm", "Đã mua", "Đã đổi trả", "Còn lại", "Đơn giá",
					"Hoàn/1 SP", "SL trả", "Nhập lại kho", "Khuyến mãi" }, 0);
		}

		void setBill(ReturnableBillDto bill) {
			lines = bill == null ? List.of() : bill.lines();
			editable = bill != null && bill.returnable();
			previousQuantities = new int[lines.size()];
			setRowCount(0);
			for (ReturnableLineDto line : lines) {
				addRow(new Object[] { line.productId(), line.productName(), line.purchasedQuantity(),
						line.returnedQuantity(), line.remainingQuantity(), Money.vnd(line.unitPrice()),
						Money.vnd(line.unitRefund()), 0, 0, promotionNote(line) });
			}
		}

		@Override
		public Class<?> getColumnClass(int column) {
			return column == COL_QUANTITY || column == COL_RESTOCK ? Integer.class : Object.class;
		}

		@Override
		public boolean isCellEditable(int row, int column) {
			ReturnableLineDto line = lines.get(row);
			return editable && line.remainingQuantity() > 0
					&& (column == COL_QUANTITY || column == COL_RESTOCK && !line.defectExchangeOnly());
		}

		private static String promotionNote(ReturnableLineDto line) {
			if (line.promotionName() == null) {
				return "";
			}
			return line.defectExchangeOnly() ? line.promotionName() + " - chỉ đổi hàng lỗi 1-1" : line.promotionName();
		}

		/** Dòng hàng khuyến mãi không đổi trả có số lượng trả: đổi đúng sản phẩm đó, cùng số lượng. */
		Map<String, Integer> defectSwaps() {
			Map<String, Integer> swaps = new LinkedHashMap<>();
			for (int row = 0; row < lines.size(); row++) {
				int quantity = valueAt(row, COL_QUANTITY);
				if (lines.get(row).defectExchangeOnly() && quantity > 0) {
					swaps.put(lines.get(row).productId(), quantity);
				}
			}
			return swaps;
		}

		/** Giữ số lượng trong giới hạn; khi tăng số lượng trả thì mặc định hàng còn nguyên vẹn. */
		void normalize(int row, int column) {
			int remaining = lines.get(row).remainingQuantity();
			int quantity = clamp(valueAt(row, COL_QUANTITY), 0, remaining);
			int restock = clamp(valueAt(row, COL_RESTOCK), 0, quantity);
			if (column == COL_QUANTITY && restock == Math.min(previousQuantities[row], quantity)
					&& quantity > previousQuantities[row]) {
				restock = quantity;
			}
			if (lines.get(row).defectExchangeOnly()) {
				restock = 0; // chỉ đổi khi lỗi: hàng trả vào kho hàng lỗi
			}
			previousQuantities[row] = quantity;
			setValueAt(quantity, row, COL_QUANTITY);
			setValueAt(restock, row, COL_RESTOCK);
		}

		List<ReturnLineRequest> selectedLines() {
			List<ReturnLineRequest> selected = new ArrayList<>();
			for (int row = 0; row < lines.size(); row++) {
				int quantity = valueAt(row, COL_QUANTITY);
				if (quantity > 0) {
					selected.add(new ReturnLineRequest(lines.get(row).productId(), quantity,
							clamp(valueAt(row, COL_RESTOCK), 0, quantity)));
				}
			}
			return selected;
		}

		private int valueAt(int row, int column) {
			return getValueAt(row, column) instanceof Integer value ? value : 0;
		}

		private static int clamp(int value, int min, int max) {
			return Math.max(min, Math.min(max, value));
		}
	}
}
