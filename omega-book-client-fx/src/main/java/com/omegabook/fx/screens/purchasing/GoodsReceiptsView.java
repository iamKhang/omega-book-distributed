package com.omegabook.fx.screens.purchasing;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

import com.omegabook.client.api.DocumentQuery;
import com.omegabook.client.format.Formats;
import com.omegabook.client.menu.Feature;
import com.omegabook.common.dto.common.PageResponse;
import com.omegabook.common.dto.purchasing.GoodsReceiptDto;
import com.omegabook.common.dto.purchasing.GoodsReceiptLineDto;
import com.omegabook.common.dto.purchasing.PurchaseOrderDto;
import com.omegabook.common.enums.Permission;
import com.omegabook.common.enums.PurchaseOrderStatus;
import com.omegabook.fx.screens.inventory.DocFilters;
import com.omegabook.fx.screens.inventory.Opener;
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
import com.omegabook.fx.ui.Ui;
import com.omegabook.fx.view.Action;
import com.omegabook.fx.view.Columns;
import com.omegabook.fx.view.DocumentView;
import com.omegabook.fx.view.Filter;
import com.omegabook.fx.view.ListQuery;

import atlantafx.base.theme.Styles;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.TableColumn;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;

/**
 * Phiếu nhập kho (thay {@code GoodsReceipt_GUI}): mỗi lần nhận hàng theo đơn đặt hàng là một phiếu, cộng kho, tính lại
 * giá vốn và ghi nợ nhà cung cấp theo giá trị nhận. "Nhận hàng theo đơn" chọn một đơn đang chờ giao của cửa hàng mình.
 */
public final class GoodsReceiptsView extends DocumentView<GoodsReceiptDto> {

	private final DocFilters filters = new DocFilters(Permission.GOODS_RECEIPT_VIEW, true);
	private final Opener opener = new Opener();
	private final ReceiveFlow receiveFlow = new ReceiveFlow();

	public GoodsReceiptsView() {
		StockStyles.apply(this);
		setId("goods-receipts-view");
		build();
		filters.loadChoices();
	}

	@Override
	protected String title() {
		return "Phiếu nhập kho";
	}

	@Override
	protected String subtitle() {
		return "Mỗi lần nhận hàng theo đơn là một phiếu: cộng kho, tính lại giá vốn, ghi nợ nhà cung cấp";
	}

	@Override
	protected String searchHint() {
		return "Mã phiếu hoặc mã đơn";
	}

	@Override
	protected List<Filter> filters() {
		return filters.filters();
	}

	@Override
	protected List<TableColumn<GoodsReceiptDto, ?>> columns() {
		return List.of(Columns.text("Mã phiếu", GoodsReceiptDto::receiptId, 140),
				Columns.dateTime("Ngày nhận", GoodsReceiptDto::receivedAt),
				Columns.text("Đơn đặt hàng", GoodsReceiptDto::purchaseOrderId, 140),
				Columns.text("Nhà cung cấp", GoodsReceiptDto::supplierName, 200),
				Columns.text("Cửa hàng", GoodsReceiptDto::storeName, 140),
				Columns.text("Người nhận", GoodsReceiptDto::employeeName, 150),
				Columns.money("Giá trị", GoodsReceiptDto::total, 120),
				Columns.formatted("Hỏng/thiếu", GoodsReceiptDto::rejectedQuantity, StockParts::blankZero, 90));
	}

	@Override
	protected PageResponse<GoodsReceiptDto> search(ListQuery query, int page, int size) {
		return api().goodsReceipts(filters.query(query), page, size);
	}

	@Override
	protected GoodsReceiptDto load(String id) {
		return api().goodsReceipt(id);
	}

	@Override
	protected String idOf(GoodsReceiptDto item) {
		return item.receiptId();
	}

	@Override
	protected double drawerWidth() {
		return 860;
	}

	@Override
	protected String detailTitle(GoodsReceiptDto value) {
		return "Phiếu nhập kho " + value.receiptId();
	}

	@Override
	protected EmptyState emptyState() {
		return new EmptyState(Icons.feature(Feature.GOODS_RECEIPTS), "Chưa có phiếu nhập kho",
				"Phiếu được lập khi nhận hàng theo một đơn đặt hàng đã đặt.");
	}

	@Override
	protected Node detail(GoodsReceiptDto receipt) {
		int accepted = receipt.lines().stream().mapToInt(GoodsReceiptLineDto::acceptedQuantity).sum();
		VBox box = new VBox(
				StockParts.docHero(receipt.receiptId(), null,
						"Theo đơn " + receipt.purchaseOrderId() + " · " + receipt.supplierName()),
				StockParts.totalBar(
						StockParts.total("receipt-total", "Giá trị (ghi nợ NCC)", Formats.money(receipt.total()),
								Tone.ACCENT),
						StockParts.total(null, "Nhận đạt", Formats.number(accepted) + " cái", null),
						StockParts.total(null, "Hỏng/thiếu", Formats.number(receipt.rejectedQuantity()),
								receipt.rejectedQuantity() > 0 ? Tone.DANGER : null)),
				StockParts.section("Thông tin",
						grid().field("Đơn đặt hàng", receipt.purchaseOrderId())
								.field("Nhà cung cấp", receipt.supplierId() + " - " + receipt.supplierName())
								.field("Cửa hàng", receipt.storeName())
								.field("Người nhận", receipt.employeeName() + " lúc "
										+ Formats.dateTime(receipt.receivedAt()))
								.field("Số chứng từ NCC", receipt.supplierDocument()).wide("Ghi chú", receipt.note())),
				StockParts.section("Dòng hàng (" + receipt.lines().size() + ")",
						StockParts.table("receipt-lines", receipt.lines(), lineColumns(), 12)));
		box.getStyleClass().add("ob-doc");
		return box;
	}

	private static List<TableColumn<GoodsReceiptLineDto, ?>> lineColumns() {
		return List.of(Columns.text("Mã sản phẩm", GoodsReceiptLineDto::productId, 110),
				Columns.text("Tên sản phẩm", GoodsReceiptLineDto::productName, 220),
				Columns.integer("Nhận đạt", GoodsReceiptLineDto::acceptedQuantity, 80),
				Columns.formatted("Hỏng/thiếu", GoodsReceiptLineDto::rejectedQuantity, StockParts::blankZero, 90),
				Columns.money("Giá nhập", GoodsReceiptLineDto::unitCost, 110),
				Columns.money("Thành tiền", GoodsReceiptLineDto::lineTotal, 120),
				Columns.text("Ghi chú", GoodsReceiptLineDto::note, 160));
	}

	@Override
	protected List<Action<GoodsReceiptDto>> actions() {
		return List.of(Action.<GoodsReceiptDto>global("Nhận hàng theo đơn", Icons.STOCK_LOW, this::receive)
				.requires(Permission.GOODS_RECEIPT_CREATE).primary());
	}

	/** Đơn đang chờ giao (đã đặt, đang nhận) của cửa hàng mình, đặt sớm nhất trước. */
	private List<PurchaseOrderDto> awaiting() {
		String store = Stores.home();
		List<PurchaseOrderDto> awaiting = new ArrayList<>();
		awaiting.addAll(api().allPurchaseOrders(
				new DocumentQuery(null, PurchaseOrderStatus.ORDERED, null, store, null, null)));
		awaiting.addAll(api().allPurchaseOrders(
				new DocumentQuery(null, PurchaseOrderStatus.RECEIVING, null, store, null, null)));
		awaiting.sort(Comparator.comparing(PurchaseOrderDto::orderedAt,
				Comparator.nullsLast(Comparator.naturalOrder())));
		return awaiting;
	}

	private void receive() {
		opener.run(this, this::awaiting, orders -> {
			if (orders.isEmpty()) {
				Toasts.info("Cửa hàng không có đơn đặt hàng nào đang chờ giao");
				return;
			}
			chooseOrder(this, orders).ifPresent(orderId -> receiveFlow.receive(this, api(), orderId,
					receipt -> reloadFirstPage(receipt.receiptId())));
		}, "Không tải được đơn đặt hàng đang chờ giao: ");
	}

	/** Chọn một đơn đang chờ giao (bấm đúp hoặc Enter để chọn). */
	static Optional<String> chooseOrder(Node owner, List<PurchaseOrderDto> orders) {
		Dialog<String> dialog = new Dialog<>();
		dialog.setTitle("Chọn đơn đặt hàng cần nhận");
		dialog.setHeaderText("Chọn đơn đặt hàng cần nhận");
		ButtonType ok = new ButtonType("Nhận hàng", ButtonBar.ButtonData.OK_DONE);
		dialog.getDialogPane().getButtonTypes().addAll(new ButtonType("Quay lại", ButtonBar.ButtonData.CANCEL_CLOSE),
				ok);
		ListView<PurchaseOrderDto> list = new ListView<>();
		list.setId("awaiting-orders");
		list.getItems().setAll(orders);
		list.setPrefSize(560, Math.min(420, 70.0 * orders.size() + 10));
		list.setCellFactory(view -> new ListCell<>() {
			@Override
			protected void updateItem(PurchaseOrderDto item, boolean empty) {
				super.updateItem(item, empty);
				setText(null);
				if (empty || item == null) {
					setGraphic(null);
					return;
				}
				VBox texts = new VBox(Ui.label(item.purchaseOrderId() + " · " + item.supplierName(),
						"ob-order-choice-title"), Ui.label("Đặt ngày " + Formats.dateTime(item.orderedAt())
								+ " · tổng " + Formats.money(item.total()) + " · đã nhận "
								+ Formats.money(item.receivedValue()), "ob-order-choice-text"));
				texts.getStyleClass().add("ob-order-choice");
				HBox row = new HBox(Ui.SPACE_3, texts, Ui.spacer(),
						new StatusBadge(Formats.label(item.status()), Tones.order(item.status())));
				row.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
				setGraphic(row);
			}
		});
		list.getSelectionModel().select(0);
		Button okButton = (Button) dialog.getDialogPane().lookupButton(ok);
		okButton.getStyleClass().add(Styles.ACCENT);
		okButton.disableProperty().bind(list.getSelectionModel().selectedItemProperty().isNull());
		list.setOnMouseClicked(e -> {
			if (e.getClickCount() == 2 && list.getSelectionModel().getSelectedItem() != null) {
				okButton.fire();
			}
		});
		dialog.getDialogPane().setContent(StockStyles.apply(new VBox(Ui.SPACE_2, StockParts.note(
				"Đơn đã đặt hoặc đang nhận dở của cửa hàng, đặt sớm nhất ở trên."), list)));
		dialog.setResultConverter(button -> button == ok && list.getSelectionModel().getSelectedItem() != null
				? list.getSelectionModel().getSelectedItem().purchaseOrderId()
				: null);
		Platform.runLater(list::requestFocus);
		return Dialogs.prepare(dialog, owner).showAndWait();
	}
}
