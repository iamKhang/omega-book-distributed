package ui;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

import javax.swing.JButton;

import com.omegabook.client.api.DocumentQuery;
import com.omegabook.client.print.Money;
import com.omegabook.client.session.ClientContext;
import com.omegabook.client.swing.DocumentScreen;
import com.omegabook.client.swing.FormDialog;
import com.omegabook.client.swing.Toasts;
import com.omegabook.client.swing.Ui;
import com.omegabook.common.dto.common.PageResponse;
import com.omegabook.common.dto.purchasing.GoodsReceiptDto;
import com.omegabook.common.dto.purchasing.PurchaseOrderDto;
import com.omegabook.common.dto.purchasing.PurchaseOrderLineDto;
import com.omegabook.common.enums.EmployeeRole;
import com.omegabook.common.enums.PurchaseOrderStatus;

/**
 * Đơn đặt hàng nhà cung cấp: lập nháp → đặt hàng → nhận hàng (một hay nhiều lần) → hoàn tất, hoặc đóng đơn khi
 * nhà cung cấp không giao tiếp phần còn thiếu. Cửa hàng trưởng lập/đặt/huỷ/đóng đơn; nhân viên bán hàng nhận
 * hàng; kế toán chỉ xem.
 */
public final class PurchaseOrderManagement_GUI extends DocumentScreen<PurchaseOrderDto> {

	private static final long serialVersionUID = 1L;

	private final JButton btn_create = Ui.primaryButton("Lập đơn", "add.svg");
	private final JButton btn_edit = Ui.button("Sửa nháp", "update.svg");
	private final JButton btn_place = Ui.button("Đặt hàng", "check.svg");
	private final JButton btn_receive = Ui.button("Nhận hàng", "add.svg");
	private final JButton btn_close = Ui.button("Đóng đơn", "close.svg");
	private final JButton btn_cancel = Ui.button("Huỷ đơn", "clear.svg");

	public PurchaseOrderManagement_GUI() {
		btn_create.addActionListener(e -> create());
		btn_edit.addActionListener(e -> edit());
		btn_place.addActionListener(e -> place());
		btn_receive.addActionListener(e -> receive());
		btn_close.addActionListener(e -> close());
		btn_cancel.addActionListener(e -> cancel());
		btn_place.setToolTipText("Chốt đơn nháp để gửi nhà cung cấp; sau khi đặt không sửa được nữa");
		btn_close.setToolTipText("Kết thúc đơn đang nhận dở khi nhà cung cấp không giao phần còn thiếu");
		build();
	}

	@Override
	protected String listTitle() {
		return "Danh sách đơn đặt hàng";
	}

	@Override
	protected String searchHint() {
		return "Mã đơn đặt hàng";
	}

	@Override
	protected Enum<?>[] statuses() {
		return new Enum<?>[] { PurchaseOrderStatus.DRAFT, PurchaseOrderStatus.ORDERED, PurchaseOrderStatus.RECEIVING,
				PurchaseOrderStatus.COMPLETED, PurchaseOrderStatus.CLOSED, PurchaseOrderStatus.CANCELLED };
	}

	@Override
	protected boolean supplierFilter() {
		return true;
	}

	@Override
	protected String[] columns() {
		return new String[] { "Mã đơn", "Ngày lập", "Nhà cung cấp", "Cửa hàng", "Trạng thái", "Tổng tiền",
				"Đã nhận" };
	}

	@Override
	protected int[] rightAlignedColumns() {
		return new int[] { 5, 6 };
	}

	@Override
	protected int[] columnWidths() {
		return new int[] { 150, 130, 220, 160, 100, 120, 120 };
	}

	@Override
	protected Object[] row(PurchaseOrderDto order) {
		return new Object[] { order.purchaseOrderId(), Ui.format(order.createdAt()), order.supplierName(),
				order.storeName(), Ui.label(order.status()), Money.vnd(order.total()), Money.vnd(order.receivedValue()) };
	}

	@Override
	protected String idOf(PurchaseOrderDto order) {
		return order.purchaseOrderId();
	}

	@Override
	protected PageResponse<PurchaseOrderDto> search(DocumentQuery query, int page, int size) {
		return api.purchaseOrders(query, page, size);
	}

	@Override
	protected PurchaseOrderDto load(String id) {
		return api.purchaseOrder(id);
	}

	@Override
	protected String[] infoFields() {
		return new String[] { "Nhà cung cấp", "Cửa hàng", "Trạng thái", "Người lập", "Ngày đặt", "Lần nhận gần nhất",
				"Tổng tiền", "Giá trị đã nhận", "Phiếu nhập kho", "Ghi chú", "Ngày đóng/huỷ", "Lí do đóng/huỷ" };
	}

	@Override
	protected String[] detailColumns() {
		return new String[] { "Mã sản phẩm", "Tên sản phẩm", "Loại", "Giá bìa/giá bán", "Chiết khấu", "Giá nhập",
				"Đặt", "Đã nhận", "Còn lại", "Thành tiền" };
	}

	@Override
	protected int[] rightAlignedDetailColumns() {
		return new int[] { 3, 4, 5, 6, 7, 8, 9 };
	}

	@Override
	protected int[] detailColumnWidths() {
		return new int[] { 110, 260, 110, 110, 80, 100, 60, 60, 60, 120 };
	}

	@Override
	protected void showDetail(PurchaseOrderDto order) {
		info("Nhà cung cấp", order.supplierId() + " - " + order.supplierName());
		info("Cửa hàng", order.storeName());
		info("Trạng thái", Ui.label(order.status()));
		info("Người lập", order.createdByName());
		info("Ngày đặt", Ui.format(order.orderedAt()));
		info("Lần nhận gần nhất", Ui.format(order.lastReceivedAt()));
		info("Tổng tiền", Money.vnd(order.total()));
		info("Giá trị đã nhận", Money.vnd(order.receivedValue()));
		info("Phiếu nhập kho",
				order.receipts().stream().map(GoodsReceiptDto::receiptId).collect(Collectors.joining(", ")));
		info("Ghi chú", order.note());
		info("Ngày đóng/huỷ", Ui.format(order.closedAt()));
		info("Lí do đóng/huỷ", order.closeReason());
		for (PurchaseOrderLineDto line : order.lines()) {
			detailModel().addRow(new Object[] { line.productId(), line.productName(), Ui.label(line.kind()),
					Money.vnd(line.price()), line.discountPercent() == null ? "" : line.discountPercent() + "%",
					Money.vnd(line.unitCost()), line.quantity(), line.receivedQuantity(), line.remainingQuantity(),
					Money.vnd(line.lineTotal()) });
		}
	}

	@Override
	protected List<JButton> actions() {
		EmployeeRole role = ClientContext.employee() == null ? null : ClientContext.employee().role();
		List<JButton> actions = new ArrayList<>();
		if (role == EmployeeRole.STORE_MANAGER) {
			actions.addAll(List.of(btn_create, btn_edit, btn_place, btn_cancel, btn_close));
		}
		if (role == EmployeeRole.STORE_MANAGER || role == EmployeeRole.SALES_STAFF) {
			actions.add(btn_receive);
		}
		return actions;
	}

	@Override
	protected void updateActions(PurchaseOrderDto order) {
		boolean mine = order != null && order.storeId().equals(myStoreId());
		PurchaseOrderStatus status = order == null ? null : order.status();
		btn_edit.setEnabled(mine && status == PurchaseOrderStatus.DRAFT);
		btn_place.setEnabled(mine && status == PurchaseOrderStatus.DRAFT);
		btn_cancel.setEnabled(mine && (status == PurchaseOrderStatus.DRAFT
				|| status == PurchaseOrderStatus.ORDERED && order.receipts().isEmpty()));
		btn_close.setEnabled(mine && status == PurchaseOrderStatus.RECEIVING);
		btn_receive.setEnabled(
				mine && (status == PurchaseOrderStatus.ORDERED || status == PurchaseOrderStatus.RECEIVING));
	}

	private void create() {
		guard.run(() -> api.suppliers(null), suppliers -> {
			PurchaseOrderDto saved = PurchaseOrderEditor.show(this, suppliers, null);
			if (saved != null) {
				Toasts.success("Đã lưu nháp đơn " + saved.purchaseOrderId() + ". Bấm \"Đặt hàng\" để chốt đơn");
				reloadFirstPage(saved.purchaseOrderId());
			}
		}, "Không tải được danh sách nhà cung cấp: ");
	}

	private void edit() {
		PurchaseOrderDto order = shown();
		if (order == null) {
			return;
		}
		guard.run(() -> api.suppliers(null), suppliers -> {
			PurchaseOrderDto saved = PurchaseOrderEditor.show(this, suppliers, order);
			if (saved != null) {
				Toasts.success("Đã cập nhật đơn " + saved.purchaseOrderId());
				display(saved);
				reload(saved.purchaseOrderId());
			}
		}, "Không tải được danh sách nhà cung cấp: ");
	}

	private void place() {
		PurchaseOrderDto order = shown();
		if (order == null || !FormDialog.confirm(this, "Đặt hàng", "Chốt đơn " + order.purchaseOrderId() + " gửi "
				+ order.supplierName() + " với tổng tiền " + Money.vnd(order.total()) + "?")) {
			return;
		}
		act(() -> api.placePurchaseOrder(order.purchaseOrderId()), "Đã đặt hàng " + order.purchaseOrderId(),
				"Không đặt hàng được: ");
	}

	private void cancel() {
		PurchaseOrderDto order = shown();
		if (order == null) {
			return;
		}
		String reason = FormDialog.askReason(this, "Huỷ đơn " + order.purchaseOrderId(), "Lí do huỷ đơn:");
		if (reason != null) {
			act(() -> api.cancelPurchaseOrder(order.purchaseOrderId(), reason), "Đã huỷ đơn " + order.purchaseOrderId(),
					"Không huỷ được đơn: ");
		}
	}

	private void close() {
		PurchaseOrderDto order = shown();
		if (order == null) {
			return;
		}
		int remaining = order.lines().stream().mapToInt(PurchaseOrderLineDto::remainingQuantity).sum();
		String reason = FormDialog.askReason(this, "Đóng đơn " + order.purchaseOrderId(), "Còn " + remaining
				+ " sản phẩm chưa giao sẽ không nhận nữa. Lí do đóng đơn:");
		if (reason != null) {
			act(() -> api.closePurchaseOrder(order.purchaseOrderId(), reason), "Đã đóng đơn " + order.purchaseOrderId(),
					"Không đóng được đơn: ");
		}
	}

	private void receive() {
		PurchaseOrderDto order = shown();
		if (order == null) {
			return;
		}
		guard.run(() -> api.purchaseOrder(order.purchaseOrderId()), fresh -> {
			GoodsReceiptDto receipt = ReceiveGoodsDialog.show(this, fresh);
			if (receipt != null) {
				Toasts.success("Đã lập phiếu nhập kho " + receipt.receiptId());
				reload(fresh.purchaseOrderId());
			}
		}, "Không tải được đơn đặt hàng: ");
	}
}
