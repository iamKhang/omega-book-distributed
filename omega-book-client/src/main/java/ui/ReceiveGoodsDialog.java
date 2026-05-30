package ui;

import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Dimension;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;

import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;
import javax.swing.table.AbstractTableModel;

import com.omegabook.client.print.Money;
import com.omegabook.client.session.ClientContext;
import com.omegabook.client.swing.FormDialog;
import com.omegabook.client.swing.Ui;
import com.omegabook.common.dto.purchasing.GoodsReceiptDto;
import com.omegabook.common.dto.purchasing.GoodsReceiptRequest;
import com.omegabook.common.dto.purchasing.PurchaseOrderDto;
import com.omegabook.common.dto.purchasing.PurchaseOrderLineDto;
import com.omegabook.common.dto.purchasing.ReceiptLineRequest;

/**
 * Nhận hàng theo đơn đặt hàng: đối chiếu từng dòng với hàng thực giao, ghi số nhận đạt (vào kho bán được) và
 * số hỏng/thiếu (không nhập kho, cần ghi chú để làm việc lại với nhà cung cấp). Nhận nhiều lần được.
 */
final class ReceiveGoodsDialog {

	private static final String[] COLUMNS = { "Mã sản phẩm", "Tên sản phẩm", "Đặt", "Đã nhận", "Còn lại", "Giá nhập",
			"Nhận đạt", "Hỏng/thiếu", "Ghi chú" };
	private static final int ACCEPTED = 6;
	private static final int REJECTED = 7;
	private static final int NOTE = 8;

	private static final class Line {
		final PurchaseOrderLineDto order;
		Integer accepted;
		Integer rejected = 0;
		String note;

		Line(PurchaseOrderLineDto order) {
			this.order = order;
			this.accepted = order.remainingQuantity();
		}
	}

	private final PurchaseOrderDto order;
	private final List<Line> lines = new ArrayList<>();
	private final LineModel model = new LineModel();
	private final JTable table = new JTable(model);
	private final JTextField txt_document = new JTextField(16);
	private final JTextField txt_note = new JTextField(30);
	private final JLabel lbl_total = Ui.bold("");

	private ReceiveGoodsDialog(PurchaseOrderDto order) {
		this.order = order;
		for (PurchaseOrderLineDto line : order.lines()) {
			if (line.remainingQuantity() > 0) {
				lines.add(new Line(line));
			}
		}
	}

	/** Trả về phiếu nhập kho vừa lập, {@code null} nếu người dùng đóng hộp thoại. */
	static GoodsReceiptDto show(Component parent, PurchaseOrderDto order) {
		ReceiveGoodsDialog dialog = new ReceiveGoodsDialog(order);
		if (dialog.lines.isEmpty()) {
			FormDialog.error(parent, "Đơn " + order.purchaseOrderId() + " đã nhận đủ hàng");
			return null;
		}
		return FormDialog.show(parent, "Nhận hàng theo đơn " + order.purchaseOrderId(), dialog.content(),
				"Lập phiếu nhập kho", dialog::submit);
	}

	private JPanel content() {
		table.setRowHeight(28);
		table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
		table.getTableHeader().setReorderingAllowed(false);
		table.putClientProperty("terminateEditOnFocusLost", Boolean.TRUE);
		Ui.columnWidths(table, 110, 240, 50, 60, 60, 90, 70, 80, 200);
		JScrollPane scroll = new JScrollPane(table);
		scroll.setPreferredSize(new Dimension(980, 300));

		JButton btn_all = Ui.button("Nhận đủ tất cả", "check.svg");
		btn_all.addActionListener(e -> fill(true));
		JButton btn_none = Ui.button("Xoá số nhận", "clear.svg");
		btn_none.addActionListener(e -> fill(false));

		JPanel header = new JPanel(new BorderLayout());
		header.add(Ui.row(Ui.bold("Nhà cung cấp:"), new JLabel(order.supplierName()), Ui.bold("Cửa hàng:"),
				new JLabel(order.storeName())), BorderLayout.NORTH);
		header.add(Ui.row(new JLabel("Số hoá đơn/phiếu giao của NCC:"), txt_document, new JLabel("Ghi chú:"), txt_note),
				BorderLayout.SOUTH);
		JPanel footer = new JPanel(new BorderLayout());
		footer.add(Ui.row(btn_all, btn_none), BorderLayout.WEST);
		footer.add(Ui.row(lbl_total), BorderLayout.EAST);

		JPanel content = new JPanel(new BorderLayout(0, 6));
		content.add(header, BorderLayout.NORTH);
		content.add(scroll, BorderLayout.CENTER);
		content.add(footer, BorderLayout.SOUTH);
		updateTotal();
		return content;
	}

	private void fill(boolean all) {
		stopEditing();
		for (Line line : lines) {
			line.accepted = all ? line.order.remainingQuantity() : 0;
		}
		model.fireTableDataChanged();
		updateTotal();
	}

	private void stopEditing() {
		if (table.isEditing()) {
			table.getCellEditor().stopCellEditing();
		}
	}

	private void updateTotal() {
		int quantity = 0;
		double total = 0;
		for (Line line : lines) {
			int accepted = line.accepted == null ? 0 : line.accepted;
			quantity += accepted;
			total += accepted * line.order.unitCost();
		}
		lbl_total.setText("Nhận đạt " + quantity + " cái, trị giá " + Money.vnd(total));
	}

	private Callable<GoodsReceiptDto> submit() {
		stopEditing();
		List<ReceiptLineRequest> requests = new ArrayList<>();
		int acceptedTotal = 0;
		for (int i = 0; i < lines.size(); i++) {
			Line line = lines.get(i);
			int accepted = line.accepted == null ? 0 : line.accepted;
			int rejected = line.rejected == null ? 0 : line.rejected;
			String productId = line.order.productId();
			if (accepted < 0 || rejected < 0) {
				return invalidRow(i, "Số lượng của " + productId + " không được âm");
			}
			if (accepted > line.order.remainingQuantity()) {
				return invalidRow(i, productId + " chỉ còn " + line.order.remainingQuantity()
						+ " cái chưa giao, không nhận quá số đã đặt (hàng giao thừa cần lập đơn bổ sung)");
			}
			String note = line.note == null || line.note.isBlank() ? null : line.note.trim();
			if (rejected > 0 && note == null) {
				return invalidRow(i, "Ghi chú lí do hỏng/thiếu của " + productId);
			}
			if (accepted > 0 || rejected > 0) {
				requests.add(new ReceiptLineRequest(productId, accepted, rejected, note));
			}
			acceptedTotal += accepted;
		}
		if (acceptedTotal == 0) {
			FormDialog.error(table, "Chưa nhận được sản phẩm nào; nếu cả lô bị trả lại, không cần lập phiếu nhập");
			return null;
		}
		String document = txt_document.getText().isBlank() ? null : txt_document.getText().trim();
		String note = txt_note.getText().isBlank() ? null : txt_note.getText().trim();
		GoodsReceiptRequest request = new GoodsReceiptRequest(order.purchaseOrderId(), document, note, requests);
		return () -> ClientContext.api().receiveGoods(request);
	}

	private <V> V invalidRow(int row, String message) {
		table.setRowSelectionInterval(row, row);
		FormDialog.error(table, message);
		return null;
	}

	private final class LineModel extends AbstractTableModel {

		private static final long serialVersionUID = 1L;

		@Override
		public int getRowCount() {
			return lines.size();
		}

		@Override
		public int getColumnCount() {
			return COLUMNS.length;
		}

		@Override
		public String getColumnName(int column) {
			return COLUMNS[column];
		}

		@Override
		public Class<?> getColumnClass(int column) {
			return column == ACCEPTED || column == REJECTED ? Integer.class : Object.class;
		}

		@Override
		public boolean isCellEditable(int row, int column) {
			return column >= ACCEPTED;
		}

		@Override
		public Object getValueAt(int row, int column) {
			Line line = lines.get(row);
			PurchaseOrderLineDto order = line.order;
			return switch (column) {
			case 0 -> order.productId();
			case 1 -> order.productName();
			case 2 -> order.quantity();
			case 3 -> order.receivedQuantity();
			case 4 -> order.remainingQuantity();
			case 5 -> Money.vnd(order.unitCost());
			case ACCEPTED -> line.accepted;
			case REJECTED -> line.rejected;
			case NOTE -> line.note;
			default -> "";
			};
		}

		@Override
		public void setValueAt(Object value, int row, int column) {
			Line line = lines.get(row);
			switch (column) {
			case ACCEPTED -> line.accepted = (Integer) value;
			case REJECTED -> line.rejected = (Integer) value;
			case NOTE -> line.note = value == null ? null : value.toString();
			default -> {
			}
			}
			fireTableRowsUpdated(row, row);
			updateTotal();
		}
	}
}
