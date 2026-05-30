package ui;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JOptionPane;

import com.omegabook.client.api.DocumentQuery;
import com.omegabook.client.print.Money;
import com.omegabook.client.session.ClientContext;
import com.omegabook.client.swing.Choice;
import com.omegabook.client.swing.DocumentScreen;
import com.omegabook.client.swing.Toasts;
import com.omegabook.client.swing.Ui;
import com.omegabook.common.dto.common.PageResponse;
import com.omegabook.common.dto.purchasing.GoodsReceiptDto;
import com.omegabook.common.dto.purchasing.GoodsReceiptLineDto;
import com.omegabook.common.dto.purchasing.PurchaseOrderDto;
import com.omegabook.common.enums.EmployeeRole;
import com.omegabook.common.enums.PurchaseOrderStatus;

/** Phiếu nhập kho: mỗi lần nhận hàng theo đơn đặt hàng là một phiếu, ghi nợ nhà cung cấp theo giá trị nhận. */
public final class GoodsReceipt_GUI extends DocumentScreen<GoodsReceiptDto> {

	private static final long serialVersionUID = 1L;

	private final JButton btn_receive = Ui.primaryButton("Nhận hàng theo đơn", "add.svg");

	public GoodsReceipt_GUI() {
		btn_receive.addActionListener(e -> receive());
		build();
	}

	@Override
	protected String listTitle() {
		return "Danh sách phiếu nhập kho";
	}

	@Override
	protected String searchHint() {
		return "Mã phiếu hoặc mã đơn";
	}

	@Override
	protected boolean supplierFilter() {
		return true;
	}

	@Override
	protected String[] columns() {
		return new String[] { "Mã phiếu", "Ngày nhận", "Đơn đặt hàng", "Nhà cung cấp", "Cửa hàng", "Người nhận",
				"Giá trị", "Hỏng/thiếu" };
	}

	@Override
	protected int[] rightAlignedColumns() {
		return new int[] { 6, 7 };
	}

	@Override
	protected int[] columnWidths() {
		return new int[] { 150, 130, 150, 200, 150, 150, 120, 80 };
	}

	@Override
	protected Object[] row(GoodsReceiptDto receipt) {
		return new Object[] { receipt.receiptId(), Ui.format(receipt.receivedAt()), receipt.purchaseOrderId(),
				receipt.supplierName(), receipt.storeName(), receipt.employeeName(), Money.vnd(receipt.total()),
				receipt.rejectedQuantity() == 0 ? "" : receipt.rejectedQuantity() };
	}

	@Override
	protected String idOf(GoodsReceiptDto receipt) {
		return receipt.receiptId();
	}

	@Override
	protected PageResponse<GoodsReceiptDto> search(DocumentQuery query, int page, int size) {
		return api.goodsReceipts(query, page, size);
	}

	@Override
	protected GoodsReceiptDto load(String id) {
		return api.goodsReceipt(id);
	}

	@Override
	protected String[] infoFields() {
		return new String[] { "Đơn đặt hàng", "Nhà cung cấp", "Cửa hàng", "Người nhận", "Số chứng từ NCC", "Giá trị",
				"Ghi chú" };
	}

	@Override
	protected String[] detailColumns() {
		return new String[] { "Mã sản phẩm", "Tên sản phẩm", "Nhận đạt", "Hỏng/thiếu", "Giá nhập", "Thành tiền",
				"Ghi chú" };
	}

	@Override
	protected int[] rightAlignedDetailColumns() {
		return new int[] { 2, 3, 4, 5 };
	}

	@Override
	protected int[] detailColumnWidths() {
		return new int[] { 110, 280, 70, 80, 110, 120, 260 };
	}

	@Override
	protected void showDetail(GoodsReceiptDto receipt) {
		info("Đơn đặt hàng", receipt.purchaseOrderId());
		info("Nhà cung cấp", receipt.supplierId() + " - " + receipt.supplierName());
		info("Cửa hàng", receipt.storeName());
		info("Người nhận", receipt.employeeName() + " lúc " + Ui.format(receipt.receivedAt()));
		info("Số chứng từ NCC", receipt.supplierDocument());
		info("Giá trị", Money.vnd(receipt.total()));
		info("Ghi chú", receipt.note());
		for (GoodsReceiptLineDto line : receipt.lines()) {
			detailModel().addRow(new Object[] { line.productId(), line.productName(), line.acceptedQuantity(),
					line.rejectedQuantity() == 0 ? "" : line.rejectedQuantity(), Money.vnd(line.unitCost()),
					Money.vnd(line.lineTotal()), Ui.text(line.note()) });
		}
	}

	@Override
	protected List<JButton> actions() {
		EmployeeRole role = ClientContext.employee() == null ? null : ClientContext.employee().role();
		return role == EmployeeRole.STORE_MANAGER || role == EmployeeRole.SALES_STAFF ? List.of(btn_receive)
				: List.of();
	}

	/** Chọn một đơn đang chờ giao của cửa hàng mình rồi mở hộp thoại nhận hàng. */
	private void receive() {
		String store = myStoreId();
		guard.run(() -> {
			List<PurchaseOrderDto> awaiting = new ArrayList<>();
			awaiting.addAll(api.allPurchaseOrders(
					new DocumentQuery(null, PurchaseOrderStatus.ORDERED, null, store, null, null)));
			awaiting.addAll(api.allPurchaseOrders(
					new DocumentQuery(null, PurchaseOrderStatus.RECEIVING, null, store, null, null)));
			awaiting.sort(Comparator.comparing(PurchaseOrderDto::orderedAt,
					Comparator.nullsLast(Comparator.naturalOrder())));
			return awaiting;
		}, awaiting -> {
			if (awaiting.isEmpty()) {
				Toasts.info("Cửa hàng không có đơn đặt hàng nào đang chờ giao");
				return;
			}
			JComboBox<Choice<String>> orders = new JComboBox<>();
			for (PurchaseOrderDto order : awaiting) {
				orders.addItem(new Choice<>(order.purchaseOrderId() + " - " + order.supplierName() + " - đặt ngày "
						+ Ui.format(order.orderedAt()) + " (" + Ui.label(order.status()) + ")", order.purchaseOrderId()));
			}
			if (JOptionPane.showConfirmDialog(this, orders, "Chọn đơn đặt hàng cần nhận", JOptionPane.OK_CANCEL_OPTION,
					JOptionPane.QUESTION_MESSAGE) != JOptionPane.OK_OPTION) {
				return;
			}
			String orderId = Choice.selected(orders);
			guard.run(() -> api.purchaseOrder(orderId), order -> {
				GoodsReceiptDto receipt = ReceiveGoodsDialog.show(this, order);
				if (receipt != null) {
					Toasts.success("Đã lập phiếu nhập kho " + receipt.receiptId());
					reloadFirstPage(receipt.receiptId());
				}
			}, "Không tải được đơn đặt hàng: ");
		}, "Không tải được đơn đặt hàng đang chờ giao: ");
	}
}
