package ui;

import java.awt.BorderLayout;
import java.awt.Dimension;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;

import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.table.DefaultTableModel;

import com.omegabook.client.api.DocumentQuery;
import com.omegabook.client.session.ClientContext;
import com.omegabook.client.swing.Choice;
import com.omegabook.client.swing.DocumentScreen;
import com.omegabook.client.swing.FormDialog;
import com.omegabook.client.swing.LineEditor;
import com.omegabook.client.swing.Toasts;
import com.omegabook.client.swing.Ui;
import com.omegabook.common.dto.common.PageResponse;
import com.omegabook.common.dto.inventory.ReceiveLineRequest;
import com.omegabook.common.dto.inventory.ReceiveTransferRequest;
import com.omegabook.common.dto.inventory.StockLineRequest;
import com.omegabook.common.dto.inventory.StoreDto;
import com.omegabook.common.dto.inventory.TransferDto;
import com.omegabook.common.dto.inventory.TransferLineDto;
import com.omegabook.common.dto.inventory.TransferRequest;
import com.omegabook.common.enums.Permission;
import com.omegabook.common.enums.TransferStatus;

/**
 * Chuyển hàng giữa các cửa hàng: lập phiếu là xuất kho đi ngay (hàng ở trạng thái đang chuyển), cửa hàng nhận
 * kiểm đếm và xác nhận số thực nhận; cửa hàng chuyển huỷ được phiếu khi hàng chưa tới (hàng về lại kho).
 */
public final class StockTransfer_GUI extends DocumentScreen<TransferDto> {

	private static final long serialVersionUID = 1L;

	private final JButton btn_create = Ui.primaryButton("Lập phiếu chuyển", "add.svg");
	private final JButton btn_receive = Ui.button("Nhận hàng", "check.svg");
	private final JButton btn_cancel = Ui.button("Huỷ phiếu", "clear.svg");

	public StockTransfer_GUI() {
		btn_create.addActionListener(e -> create());
		btn_receive.addActionListener(e -> receive());
		btn_cancel.addActionListener(e -> cancel());
		build();
	}

	@Override
	protected String listTitle() {
		return "Danh sách phiếu chuyển kho";
	}

	@Override
	protected Permission viewPermission() {
		return Permission.TRANSFER_VIEW;
	}

	@Override
	protected String searchHint() {
		return "Mã phiếu chuyển";
	}

	@Override
	protected Enum<?>[] statuses() {
		return TransferStatus.values();
	}

	@Override
	protected String[] columns() {
		return new String[] { "Mã phiếu", "Ngày chuyển", "Từ cửa hàng", "Đến cửa hàng", "Trạng thái", "Số lượng",
				"Thiếu khi nhận" };
	}

	@Override
	protected int[] rightAlignedColumns() {
		return new int[] { 5, 6 };
	}

	@Override
	protected int[] columnWidths() {
		return new int[] { 150, 130, 180, 180, 110, 80, 100 };
	}

	@Override
	protected Object[] row(TransferDto item) {
		return new Object[] { item.transferId(), Ui.format(item.createdAt()), item.fromStoreName(), item.toStoreName(),
				Ui.label(item.status()), item.totalQuantity(), item.shortage() == 0 ? "" : item.shortage() };
	}

	@Override
	protected String idOf(TransferDto item) {
		return item.transferId();
	}

	@Override
	protected PageResponse<TransferDto> search(DocumentQuery query, int page, int size) {
		return api.transfers(query, page, size);
	}

	@Override
	protected TransferDto load(String id) {
		return api.transfer(id);
	}

	@Override
	protected String[] infoFields() {
		return new String[] { "Từ cửa hàng", "Đến cửa hàng", "Trạng thái", "Người chuyển", "Ngày nhận/huỷ",
				"Người nhận/huỷ", "Ghi chú", "Ghi chú khi nhận/huỷ" };
	}

	@Override
	protected String[] detailColumns() {
		return new String[] { "Mã sản phẩm", "Tên sản phẩm", "Số lượng chuyển", "Thực nhận", "Ghi chú" };
	}

	@Override
	protected int[] rightAlignedDetailColumns() {
		return new int[] { 2, 3 };
	}

	@Override
	protected int[] detailColumnWidths() {
		return new int[] { 110, 320, 110, 90, 300 };
	}

	@Override
	protected void showDetail(TransferDto item) {
		info("Từ cửa hàng", item.fromStoreName());
		info("Đến cửa hàng", item.toStoreName());
		info("Trạng thái", Ui.label(item.status()));
		info("Người chuyển", item.createdByName() + " lúc " + Ui.format(item.createdAt()));
		info("Ngày nhận/huỷ", Ui.format(item.closedAt()));
		info("Người nhận/huỷ", item.closedByName());
		info("Ghi chú", item.note());
		info("Ghi chú khi nhận/huỷ", item.receiveNote());
		for (TransferLineDto line : item.lines()) {
			detailModel().addRow(new Object[] { line.productId(), line.productName(), line.quantity(),
					line.receivedQuantity() == null ? "" : line.receivedQuantity(), Ui.text(line.note()) });
		}
	}

	@Override
	protected List<JButton> actions() {
		List<JButton> actions = new ArrayList<>();
		if (ClientContext.can(Permission.TRANSFER_CREATE)) {
			actions.add(btn_create);
		}
		if (ClientContext.canAnywhere(Permission.TRANSFER_CANCEL)) {
			actions.add(btn_cancel);
		}
		if (ClientContext.can(Permission.TRANSFER_RECEIVE)) {
			actions.add(btn_receive);
		}
		return actions;
	}

	@Override
	protected void updateActions(TransferDto item) {
		boolean inTransit = item != null && item.status() == TransferStatus.IN_TRANSIT;
		btn_receive.setEnabled(inTransit && item.toStoreId().equals(myStoreId()));
		// Huỷ phiếu đang chuyển: cần quyền tại cửa hàng chuyển đi (không nhất thiết là cửa hàng gốc).
		btn_cancel.setEnabled(inTransit && canAt(Permission.TRANSFER_CANCEL, item.fromStoreId()));
	}

	private void create() {
		JComboBox<Choice<String>> cmb_store = new JComboBox<>();
		for (StoreDto store : stores()) {
			if (!store.storeId().equals(myStoreId())) {
				cmb_store.addItem(new Choice<>(store.name(), store.storeId()));
			}
		}
		if (cmb_store.getItemCount() == 0) {
			Toasts.warning("Không có cửa hàng nào khác để chuyển hàng tới");
			return;
		}
		JTextField txt_note = new JTextField(36);
		LineEditor lines = new LineEditor();
		JPanel header = new JPanel(new BorderLayout());
		header.add(Ui.row(new JLabel("Chuyển đến:"), cmb_store), BorderLayout.NORTH);
		header.add(Ui.row(new JLabel("Ghi chú:"), txt_note), BorderLayout.SOUTH);
		JPanel content = new JPanel(new BorderLayout(0, 6));
		content.add(header, BorderLayout.NORTH);
		content.add(lines, BorderLayout.CENTER);
		TransferDto created = FormDialog.show(this, "Lập phiếu chuyển kho (chỉ chuyển hàng bán được)", content,
				"Xuất chuyển", () -> {
					String toStore = Choice.selected(cmb_store);
					String problem = lines.validateRows();
					if (problem != null) {
						FormDialog.error(lines, problem);
						return null;
					}
					List<StockLineRequest> requests = new ArrayList<>();
					lines.rows().forEach(row -> requests.add(new StockLineRequest(row.productId(), row.quantity(), null)));
					String note = txt_note.getText().isBlank() ? null : txt_note.getText().trim();
					TransferRequest request = new TransferRequest(toStore, note, requests);
					return () -> api.createTransfer(request);
				});
		if (created != null) {
			Toasts.success("Đã xuất chuyển " + created.transferId() + " đến " + created.toStoreName());
			reloadFirstPage(created.transferId());
		}
	}

	private void receive() {
		TransferDto transfer = shown();
		if (transfer == null) {
			return;
		}
		DefaultTableModel model = new DefaultTableModel(
				new String[] { "Mã sản phẩm", "Tên sản phẩm", "Số lượng chuyển", "Thực nhận", "Ghi chú" }, 0) {
			private static final long serialVersionUID = 1L;

			@Override
			public boolean isCellEditable(int row, int column) {
				return column >= 3;
			}

			@Override
			public Class<?> getColumnClass(int column) {
				return column == 3 ? Integer.class : Object.class;
			}
		};
		for (TransferLineDto line : transfer.lines()) {
			model.addRow(new Object[] { line.productId(), line.productName(), line.quantity(), line.quantity(), "" });
		}
		JTable table = Ui.table(model);
		table.putClientProperty("terminateEditOnFocusLost", Boolean.TRUE);
		Ui.columnWidths(table, 110, 280, 110, 90, 260);
		JScrollPane scroll = new JScrollPane(table);
		scroll.setPreferredSize(new Dimension(860, 280));
		JTextField txt_note = new JTextField(40);
		JPanel content = new JPanel(new BorderLayout(0, 6));
		content.add(Ui.row(new JLabel("Từ " + transfer.fromStoreName() + ". Kiểm đếm và sửa số thực nhận nếu thiếu.")),
				BorderLayout.NORTH);
		content.add(scroll, BorderLayout.CENTER);
		content.add(Ui.row(new JLabel("Ghi chú:"), txt_note), BorderLayout.SOUTH);
		TransferDto received = FormDialog.show(this, "Nhận hàng chuyển kho " + transfer.transferId(), content,
				"Xác nhận nhận hàng", () -> receiveRequest(transfer, table, model, txt_note));
		if (received != null) {
			Toasts.success("Đã nhận hàng " + received.transferId()
					+ (received.shortage() > 0 ? ", thiếu " + received.shortage() + " sản phẩm" : ""));
			display(received);
			reload(received.transferId());
		}
	}

	private Callable<TransferDto> receiveRequest(TransferDto transfer, JTable table, DefaultTableModel model,
			JTextField txt_note) {
		if (table.isEditing()) {
			table.getCellEditor().stopCellEditing();
		}
		List<ReceiveLineRequest> lines = new ArrayList<>();
		for (int i = 0; i < model.getRowCount(); i++) {
			String productId = (String) model.getValueAt(i, 0);
			int sent = (Integer) model.getValueAt(i, 2);
			Integer received = (Integer) model.getValueAt(i, 3);
			String note = model.getValueAt(i, 4) == null ? "" : model.getValueAt(i, 4).toString().trim();
			if (received == null || received < 0 || received > sent) {
				table.setRowSelectionInterval(i, i);
				FormDialog.error(table, "Số thực nhận của " + productId + " phải từ 0 đến " + sent);
				return null;
			}
			if (received < sent && note.isEmpty()) {
				table.setRowSelectionInterval(i, i);
				FormDialog.error(table, productId + " nhận thiếu " + (sent - received) + ", cần ghi chú lí do");
				return null;
			}
			lines.add(new ReceiveLineRequest(productId, received, note.isEmpty() ? null : note));
		}
		String note = txt_note.getText().isBlank() ? null : txt_note.getText().trim();
		ReceiveTransferRequest request = new ReceiveTransferRequest(note, lines);
		return () -> api.receiveTransfer(transfer.transferId(), request);
	}

	private void cancel() {
		TransferDto transfer = shown();
		if (transfer == null) {
			return;
		}
		String reason = FormDialog.askReason(this, "Huỷ phiếu " + transfer.transferId(),
				"Hàng sẽ được nhập lại kho cửa hàng chuyển. Lí do huỷ:");
		if (reason != null) {
			act(() -> api.cancelTransfer(transfer.transferId(), reason), "Đã huỷ phiếu " + transfer.transferId(),
					"Không huỷ được phiếu: ");
		}
	}
}
