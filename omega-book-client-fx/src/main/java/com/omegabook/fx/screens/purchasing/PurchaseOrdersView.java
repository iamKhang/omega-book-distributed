package com.omegabook.fx.screens.purchasing;

import java.util.List;

import com.omegabook.client.format.Formats;
import com.omegabook.client.menu.Feature;
import com.omegabook.common.dto.catalog.SupplierDto;
import com.omegabook.common.dto.common.PageResponse;
import com.omegabook.common.dto.purchasing.GoodsReceiptDto;
import com.omegabook.common.dto.purchasing.PurchaseOrderDto;
import com.omegabook.common.dto.purchasing.PurchaseOrderLineDto;
import com.omegabook.common.enums.Permission;
import com.omegabook.common.enums.PurchaseOrderStatus;
import com.omegabook.fx.screens.inventory.DocFilters;
import com.omegabook.fx.screens.inventory.Opener;
import com.omegabook.fx.screens.inventory.StatusTimeline;
import com.omegabook.fx.screens.inventory.StockParts;
import com.omegabook.fx.screens.inventory.StockStyles;
import com.omegabook.fx.screens.inventory.Stores;
import com.omegabook.fx.screens.inventory.Tones;
import com.omegabook.fx.ui.Dialogs;
import com.omegabook.fx.ui.EmptyState;
import com.omegabook.fx.ui.Icons;
import com.omegabook.fx.ui.StatusBadge;
import com.omegabook.fx.ui.Toasts;
import com.omegabook.fx.ui.Tone;
import com.omegabook.fx.view.Action;
import com.omegabook.fx.view.Columns;
import com.omegabook.fx.view.DocumentView;
import com.omegabook.fx.view.Filter;
import com.omegabook.fx.view.ListQuery;

import javafx.scene.Node;
import javafx.scene.control.TableColumn;
import javafx.scene.layout.VBox;

/**
 * Đơn đặt hàng nhà cung cấp (thay {@code PurchaseOrderManagement_GUI}): nháp → đã đặt → nhận một hay nhiều đợt →
 * hoàn tất; đóng đơn đang nhận dở khi nhà cung cấp không giao nốt; huỷ đơn nháp hoặc đã đặt chưa nhận lần nào. Cửa
 * hàng trưởng lập, sửa, đặt, đóng, huỷ đơn của cửa hàng mình; nhân viên nhận hàng; kế toán chỉ xem. Server kiểm tra
 * lại mọi thao tác.
 */
public final class PurchaseOrdersView extends DocumentView<PurchaseOrderDto> {

	private static final String NOT_MINE = "Chỉ cửa hàng lập đơn mới thao tác được trên đơn này";

	private final DocFilters filters = new DocFilters(Permission.PURCHASE_ORDER_VIEW, true,
			PurchaseOrderStatus.DRAFT, PurchaseOrderStatus.ORDERED, PurchaseOrderStatus.RECEIVING,
			PurchaseOrderStatus.COMPLETED, PurchaseOrderStatus.CLOSED, PurchaseOrderStatus.CANCELLED);
	private final Opener opener = new Opener();
	private final ReceiveFlow receiveFlow = new ReceiveFlow();

	public PurchaseOrdersView() {
		StockStyles.apply(this);
		setId("purchase-orders-view");
		build();
		filters.loadChoices();
	}

	@Override
	protected String title() {
		return "Đơn đặt hàng";
	}

	@Override
	protected String subtitle() {
		return "Lập nháp, đặt hàng, nhận nhiều đợt; đóng hoặc huỷ theo trạng thái";
	}

	@Override
	protected String searchHint() {
		return "Mã đơn hoặc tên nhà cung cấp";
	}

	@Override
	protected List<Filter> filters() {
		return filters.filters();
	}

	@Override
	protected List<TableColumn<PurchaseOrderDto, ?>> columns() {
		return List.of(Columns.text("Mã đơn", PurchaseOrderDto::purchaseOrderId, 140),
				Columns.dateTime("Ngày lập", PurchaseOrderDto::createdAt),
				Columns.text("Nhà cung cấp", PurchaseOrderDto::supplierName, 220),
				Columns.text("Cửa hàng", PurchaseOrderDto::storeName, 150),
				Columns.badge("Trạng thái", PurchaseOrderDto::status, Tones::order, 120),
				Columns.money("Tổng tiền", PurchaseOrderDto::total, 130),
				Columns.money("Đã nhận", PurchaseOrderDto::receivedValue, 130));
	}

	@Override
	protected PageResponse<PurchaseOrderDto> search(ListQuery query, int page, int size) {
		return api().purchaseOrders(filters.query(query), page, size);
	}

	@Override
	protected PurchaseOrderDto load(String id) {
		return api().purchaseOrder(id);
	}

	@Override
	protected String idOf(PurchaseOrderDto item) {
		return item.purchaseOrderId();
	}

	@Override
	protected double drawerWidth() {
		return 920;
	}

	@Override
	protected String detailTitle(PurchaseOrderDto value) {
		return "Đơn đặt hàng " + value.purchaseOrderId();
	}

	@Override
	protected EmptyState emptyState() {
		return new EmptyState(Icons.feature(Feature.PURCHASE_ORDERS), "Chưa có đơn đặt hàng",
				"Lập đơn nháp, thêm sản phẩm theo mã hoặc từ gợi ý hàng sắp hết, rồi đặt hàng.");
	}

	@Override
	protected Node detail(PurchaseOrderDto order) {
		int remaining = order.lines().stream().mapToInt(PurchaseOrderLineDto::remainingQuantity).sum();
		int ordered = order.lines().stream().mapToInt(PurchaseOrderLineDto::quantity).sum();
		VBox box = new VBox(
				StockParts.docHero(order.purchaseOrderId(),
						new StatusBadge(Formats.label(order.status()), Tones.order(order.status())),
						order.supplierName() + " · " + order.storeName()),
				new StatusTimeline(StatusTimeline.purchaseOrder(order)),
				StockParts.totalBar(StockParts.total("po-detail-total", "Tổng tiền", Formats.money(order.total()),
						Tone.ACCENT),
						StockParts.total(null, "Giá trị đã nhận", Formats.money(order.receivedValue()), null),
						StockParts.total("po-detail-remaining", "Còn chờ giao",
								Formats.number(remaining) + "/" + Formats.number(ordered) + " cái",
								remaining > 0 && order.status() == PurchaseOrderStatus.RECEIVING ? Tone.WARNING
										: null)),
				StockParts.section("Thông tin", info(order)),
				StockParts.section("Dòng hàng (" + order.lines().size() + ")",
						StockParts.table("po-lines", order.lines(), lineColumns(), 10)));
		box.getStyleClass().add("ob-doc");
		if (!order.receipts().isEmpty()) {
			box.getChildren().add(StockParts.section("Phiếu nhập kho (" + order.receipts().size() + ")",
					StockParts.table("po-receipts", order.receipts(), receiptColumns(), 6)));
		}
		return box;
	}

	private Node info(PurchaseOrderDto order) {
		var grid = grid().field("Nhà cung cấp", order.supplierId() + " - " + order.supplierName())
				.field("Cửa hàng", order.storeName()).field("Người lập", order.createdByName())
				.field("Ngày lập", Formats.dateTime(order.createdAt()))
				.field("Ngày đặt", Formats.dateTime(order.orderedAt()))
				.field("Lần nhận gần nhất", Formats.dateTime(order.lastReceivedAt()));
		grid.wide("Ghi chú", order.note());
		if (order.closedAt() != null || order.closeReason() != null) {
			grid.field("Ngày đóng/huỷ", Formats.dateTime(order.closedAt())).field("Lí do đóng/huỷ",
					order.closeReason());
		}
		return grid;
	}

	static List<TableColumn<PurchaseOrderLineDto, ?>> lineColumns() {
		return List.of(Columns.text("Mã sản phẩm", PurchaseOrderLineDto::productId, 100),
				Columns.text("Tên sản phẩm", PurchaseOrderLineDto::productName, 200),
				Columns.money("Giá bìa/bán", PurchaseOrderLineDto::price, 100),
				Columns.formatted("CK", PurchaseOrderLineDto::discountPercent, Formats::percent, 60),
				Columns.money("Giá nhập", PurchaseOrderLineDto::unitCost, 100),
				StockParts.progress("Đã nhận/đặt", PurchaseOrderLineDto::receivedQuantity,
						PurchaseOrderLineDto::quantity, 140),
				Columns.integer("Còn lại", PurchaseOrderLineDto::remainingQuantity, 70),
				Columns.money("Thành tiền", PurchaseOrderLineDto::lineTotal, 110));
	}

	private static List<TableColumn<GoodsReceiptDto, ?>> receiptColumns() {
		return List.of(Columns.text("Mã phiếu", GoodsReceiptDto::receiptId, 140),
				Columns.dateTime("Ngày nhận", GoodsReceiptDto::receivedAt),
				Columns.text("Người nhận", GoodsReceiptDto::employeeName, 160),
				Columns.text("Số chứng từ NCC", GoodsReceiptDto::supplierDocument, 140),
				Columns.integer("Hỏng/thiếu", GoodsReceiptDto::rejectedQuantity, 90),
				Columns.money("Giá trị", GoodsReceiptDto::total, 120));
	}

	// ---------------------------------------------------------------- thao tác

	private static boolean mine(PurchaseOrderDto order) {
		return order != null && Stores.isHome(order.storeId());
	}

	private static boolean is(PurchaseOrderDto order, PurchaseOrderStatus... statuses) {
		for (PurchaseOrderStatus status : statuses) {
			if (order.status() == status) {
				return true;
			}
		}
		return false;
	}

	@Override
	protected List<Action<PurchaseOrderDto>> actions() {
		return List.of(Action.<PurchaseOrderDto>global("Lập đơn", Icons.ADD, this::create)
				.requires(Permission.PURCHASE_ORDER_MANAGE).primary(),
				Action.<PurchaseOrderDto>onItem("Đặt hàng", Icons.SAVE, this::place)
						.requires(Permission.PURCHASE_ORDER_MANAGE)
						.visibleWhen(o -> is(o, PurchaseOrderStatus.DRAFT))
						.enabledWhen(PurchaseOrdersView::mine, NOT_MINE).primary(),
				Action.<PurchaseOrderDto>onItem("Nhận hàng", Icons.STOCK_LOW, this::receive)
						.requires(Permission.GOODS_RECEIPT_CREATE)
						.visibleWhen(o -> is(o, PurchaseOrderStatus.ORDERED, PurchaseOrderStatus.RECEIVING))
						.enabledWhen(PurchaseOrdersView::mine, "Chỉ cửa hàng đặt hàng mới nhận được hàng của đơn này")
						.primary(),
				Action.<PurchaseOrderDto>onItem("Sửa nháp", Icons.EDIT, this::edit)
						.requires(Permission.PURCHASE_ORDER_MANAGE)
						.visibleWhen(o -> is(o, PurchaseOrderStatus.DRAFT))
						.enabledWhen(PurchaseOrdersView::mine, NOT_MINE),
				Action.<PurchaseOrderDto>onItem("Đóng đơn", Icons.CLOSE, this::close)
						.requires(Permission.PURCHASE_ORDER_MANAGE)
						.visibleWhen(o -> is(o, PurchaseOrderStatus.RECEIVING))
						.enabledWhen(PurchaseOrdersView::mine, NOT_MINE),
				Action.<PurchaseOrderDto>onItem("Huỷ đơn", Icons.DELETE, this::cancel)
						.requires(Permission.PURCHASE_ORDER_MANAGE)
						.visibleWhen(o -> is(o, PurchaseOrderStatus.DRAFT, PurchaseOrderStatus.ORDERED))
						.enabledWhen(o -> mine(o) && (is(o, PurchaseOrderStatus.DRAFT) || o.receipts().isEmpty()),
								"Đơn đã nhận hàng không huỷ được; dùng Đóng đơn khi nhà cung cấp không giao nốt")
						.danger());
	}

	private void create() {
		opener.run(this, () -> api().suppliers(null),
				suppliers -> PurchaseOrderEditor.open(this, api(), suppliers, null).ifPresent(saved -> {
					Toasts.success("Đã lưu nháp đơn " + saved.purchaseOrderId() + ". Bấm \"Đặt hàng\" để chốt đơn");
					reloadFirstPage(saved.purchaseOrderId());
				}), "Không tải được danh sách nhà cung cấp: ");
	}

	private record EditData(List<SupplierDto> suppliers, PurchaseOrderDto order) {
	}

	private void edit(PurchaseOrderDto shown) {
		String id = shown.purchaseOrderId();
		opener.run(this, () -> new EditData(api().suppliers(null), api().purchaseOrder(id)), data -> {
			if (data.order().status() != PurchaseOrderStatus.DRAFT) {
				Toasts.warning("Đơn " + id + " không còn là nháp (" + Formats.label(data.order().status())
						+ "), không sửa được nữa");
				display(data.order());
				reload(id);
				return;
			}
			PurchaseOrderEditor.open(this, api(), data.suppliers(), data.order()).ifPresent(saved -> {
				Toasts.success("Đã cập nhật đơn " + saved.purchaseOrderId());
				display(saved);
				reload(saved.purchaseOrderId());
			});
		}, "Không tải được đơn đặt hàng: ");
	}

	private void place(PurchaseOrderDto order) {
		if (Dialogs.confirm(this, "Đặt hàng",
				"Chốt đơn " + order.purchaseOrderId() + " gửi " + order.supplierName() + " với tổng tiền "
						+ Formats.money(order.total()) + "?",
				"Sau khi đặt, đơn không sửa được nữa.", "Đặt hàng")) {
			act(() -> api().placePurchaseOrder(order.purchaseOrderId()), "Đã đặt hàng " + order.purchaseOrderId(),
					"Không đặt hàng được: ");
		}
	}

	private void cancel(PurchaseOrderDto order) {
		Dialogs.askReason(this, "Huỷ đơn " + order.purchaseOrderId(), "Lí do huỷ đơn:")
				.ifPresent(reason -> act(() -> api().cancelPurchaseOrder(order.purchaseOrderId(), reason),
						"Đã huỷ đơn " + order.purchaseOrderId(), "Không huỷ được đơn: "));
	}

	private void close(PurchaseOrderDto order) {
		int remaining = order.lines().stream().mapToInt(PurchaseOrderLineDto::remainingQuantity).sum();
		Dialogs.askReason(this, "Đóng đơn " + order.purchaseOrderId(),
				"Còn " + remaining + " sản phẩm chưa giao sẽ không nhận nữa. Lí do đóng đơn:")
				.ifPresent(reason -> act(() -> api().closePurchaseOrder(order.purchaseOrderId(), reason),
						"Đã đóng đơn " + order.purchaseOrderId(), "Không đóng được đơn: "));
	}

	private void receive(PurchaseOrderDto order) {
		receiveFlow.receive(this, api(), order.purchaseOrderId(), receipt -> reload(order.purchaseOrderId()));
	}
}
