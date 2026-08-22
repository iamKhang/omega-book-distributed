package com.omegabook.fx.screens.purchasing;

import java.util.List;
import java.util.Optional;
import java.util.concurrent.Callable;

import com.omegabook.client.api.OmegaBookApi;
import com.omegabook.client.format.Formats;
import com.omegabook.common.dto.purchasing.GoodsReceiptDto;
import com.omegabook.common.dto.purchasing.GoodsReceiptRequest;
import com.omegabook.common.dto.purchasing.PurchaseOrderDto;
import com.omegabook.fx.screens.inventory.Converters;
import com.omegabook.fx.screens.inventory.FitDialog;
import com.omegabook.fx.screens.inventory.StockParts;
import com.omegabook.fx.screens.inventory.StockStyles;
import com.omegabook.fx.ui.Icons;
import com.omegabook.fx.ui.Tone;
import com.omegabook.fx.ui.Ui;
import com.omegabook.fx.view.Columns;
import com.omegabook.fx.view.EditingCell;
import com.omegabook.fx.view.FormDialog;

import atlantafx.base.theme.Styles;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.collections.FXCollections;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

/**
 * Nhận hàng theo đơn đặt hàng (thay {@code ReceiveGoodsDialog} của Swing): đối chiếu từng dòng (đặt, đã nhận, còn
 * lại) với hàng thực giao, ghi số nhận đạt (vào kho bán được) và số hỏng/thiếu (không nhập kho, cần ghi chú). Nhận
 * nhiều lần được; mỗi lần là một phiếu nhập kho. Số nhận không vượt số còn lại (server cũng chặn:
 * {@code RECEIPT_QUANTITY_EXCEEDED}).
 */
final class ReceiveGoodsDialog {

	private final PurchaseOrderDto order;
	private final ReceiptLines plan;
	private final TableView<ReceiptLines.Line> table;
	private final TextField document = new TextField();
	private final TextField note = new TextField();
	private final Label quantity = Ui.label("", "ob-total-value");
	private final Label value = Ui.label("", "ob-total-value");
	private final Label rejected = Ui.label("", "ob-total-value");

	private ReceiveGoodsDialog(PurchaseOrderDto order) {
		this.order = order;
		this.plan = new ReceiptLines(order);
		table = new TableView<>(FXCollections.observableArrayList(plan.lines()));
		table.setId("receive-table");
		table.setEditable(true);
		table.getStyleClass().addAll("ob-table", Styles.BORDERED);
		table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
		table.getColumns().setAll(columns());
		table.setPrefHeight(Math.min(420, 44 + 40 * Math.max(3, plan.lines().size())));
		VBox.setVgrow(table, Priority.ALWAYS);
		for (ReceiptLines.Line line : plan.lines()) {
			line.accepted.addListener((obs, old, now) -> updateTotals());
			line.rejected.addListener((obs, old, now) -> updateTotals());
		}
		document.setId("receive-document");
		document.setPromptText("Số hoá đơn hoặc phiếu giao hàng");
		note.setId("receive-note");
		note.setPromptText("Ghi chú chung của lần nhận");
		quantity.setId("receive-quantity");
		value.setId("receive-value");
		rejected.setId("receive-rejected");
		updateTotals();
	}

	private List<TableColumn<ReceiptLines.Line, ?>> columns() {
		TableColumn<ReceiptLines.Line, Integer> accepted = new TableColumn<>("Nhận đạt");
		accepted.setCellValueFactory(cell -> cell.getValue().accepted);
		accepted.setCellFactory(c -> editable(new EditingCell<>(Converters.INTEGER, "number")));
		accepted.setOnEditCommit(e -> e.getRowValue().accepted.set(e.getNewValue()));
		accepted.setPrefWidth(90);
		TableColumn<ReceiptLines.Line, Integer> rejectedColumn = new TableColumn<>("Hỏng/thiếu");
		rejectedColumn.setCellValueFactory(cell -> cell.getValue().rejected);
		rejectedColumn.setCellFactory(c -> editable(new EditingCell<>(Converters.INTEGER, "number")));
		rejectedColumn.setOnEditCommit(e -> e.getRowValue().rejected.set(e.getNewValue()));
		rejectedColumn.setPrefWidth(90);
		TableColumn<ReceiptLines.Line, String> noteColumn = new TableColumn<>("Ghi chú");
		noteColumn.setCellValueFactory(cell -> cell.getValue().note);
		noteColumn.setCellFactory(c -> editable(new EditingCell<>(Converters.TEXT, null)));
		noteColumn.setOnEditCommit(e -> e.getRowValue().note.set(e.getNewValue()));
		noteColumn.setPrefWidth(200);
		TableColumn<ReceiptLines.Line, Number> after = new TableColumn<>("Còn sau lần này");
		after.setCellValueFactory(cell -> new ReadOnlyObjectWrapper<>(cell.getValue().leftAfter()));
		after.getStyleClass().add("number");
		after.setCellFactory(c -> new javafx.scene.control.TableCell<>() {
			{
				getStyleClass().add("number");
			}

			@Override
			protected void updateItem(Number item, boolean empty) {
				super.updateItem(item, empty);
				setText(empty || item == null ? null : item.intValue() == 0 ? "Đủ" : Formats.number(item.intValue()));
			}
		});
		after.setPrefWidth(110);
		// "Còn sau" phụ thuộc số nhận: vẽ lại khi số nhận đổi
		for (ReceiptLines.Line line : plan.lines()) {
			line.accepted.addListener((obs, old, now) -> table.refresh());
		}
		return List.of(Columns.text("Mã sản phẩm", l -> l.order().productId(), 110),
				Columns.text("Tên sản phẩm", l -> l.order().productName(), 220),
				Columns.integer("Đặt", l -> l.order().quantity(), 60),
				Columns.integer("Đã nhận", l -> l.order().receivedQuantity(), 70),
				Columns.integer("Còn lại", l -> l.order().remainingQuantity(), 70),
				Columns.money("Giá nhập", l -> l.order().unitCost(), 100), accepted, rejectedColumn, after,
				noteColumn);
	}

	private static <S, V> EditingCell<S, V> editable(EditingCell<S, V> cell) {
		cell.getStyleClass().add("editable-cell");
		return cell;
	}

	private void updateTotals() {
		quantity.setText(Formats.number(plan.acceptedQuantity()) + " cái");
		value.setText(Formats.money(plan.acceptedValue()));
		rejected.setText(Formats.number(plan.rejectedQuantity()));
	}

	private Node content() {
		Button all = Ui.button("Nhận đủ tất cả", Icons.SAVE);
		all.setId("receive-all");
		all.setOnAction(e -> {
			table.edit(-1, null);
			plan.fill(true);
			table.refresh();
		});
		Button none = Ui.button("Xoá số nhận", Icons.CLOSE);
		none.setId("receive-none");
		none.setOnAction(e -> {
			table.edit(-1, null);
			plan.fill(false);
			table.refresh();
		});
		HBox.setHgrow(document, Priority.ALWAYS);
		HBox.setHgrow(note, Priority.ALWAYS);
		VBox documentBox = StockParts.field("Số hoá đơn/phiếu giao của NCC", document);
		VBox noteBox = StockParts.field("Ghi chú", note);
		HBox.setHgrow(documentBox, Priority.ALWAYS);
		HBox.setHgrow(noteBox, Priority.ALWAYS);
		HBox fields = new HBox(Ui.SPACE_3, documentBox, noteBox);
		fields.getStyleClass().add("ob-form-row");
		VBox totalQuantity = box("Nhận đạt (vào kho bán được)", quantity, null);
		VBox totalValue = box("Trị giá nhập, ghi nợ nhà cung cấp", value, Tone.ACCENT);
		VBox totalRejected = box("Hỏng/thiếu (không nhập kho)", rejected, Tone.DANGER);
		HBox bar = StockParts.totalBar(totalValue, totalQuantity, totalRejected);
		VBox box = new VBox(Ui.SPACE_3,
				StockParts.callout(Icons.INFO, "Nhà cung cấp " + order.supplierName() + " · " + order.storeName()
						+ ". Số nhận đạt mặc định bằng số còn lại; sửa ô có nền màu nếu giao thiếu, hàng hỏng ghi ở cột"
						+ " Hỏng/thiếu kèm ghi chú.", Tone.INFO),
				fields, Ui.row(Ui.SPACE_2, all, none), table, bar);
		box.getStyleClass().add("ob-doc-form");
		box.setPrefWidth(1080);
		return StockStyles.apply(box);
	}

	private static VBox box(String label, Label value, Tone tone) {
		VBox box = new VBox(Ui.label(label, "ob-total-label"), value);
		box.getStyleClass().add("ob-total");
		if (tone != null) {
			box.getStyleClass().add(tone.styleClass());
		}
		return box;
	}

	private Callable<GoodsReceiptDto> submit(FormDialog<GoodsReceiptDto> form, OmegaBookApi api) {
		ReceiptLines.Problem problem = plan.validate();
		if (problem != null) {
			if (problem.index() >= 0) {
				table.getSelectionModel().select(problem.index());
				table.scrollTo(problem.index());
			}
			form.error(problem.message());
			return null;
		}
		GoodsReceiptRequest request = plan.request(document.getText(), note.getText());
		return () -> api.receiveGoods(request);
	}

	/** Mở hộp thoại; phiếu nhập kho vừa lập, rỗng nếu đóng hoặc đơn đã nhận đủ. */
	static Optional<GoodsReceiptDto> open(Node owner, OmegaBookApi api, PurchaseOrderDto order) {
		ReceiveGoodsDialog dialog = new ReceiveGoodsDialog(order);
		if (dialog.plan.isEmpty()) {
			com.omegabook.fx.ui.Dialogs.warning(owner, "Nhận hàng", "Đơn " + order.purchaseOrderId()
					+ " đã nhận đủ hàng");
			return Optional.empty();
		}
		@SuppressWarnings("unchecked")
		FormDialog<GoodsReceiptDto>[] holder = new FormDialog[1];
		holder[0] = FormDialog.create(owner, "Nhận hàng theo đơn " + order.purchaseOrderId(), dialog.content(),
				"Lập phiếu nhập kho", () -> dialog.submit(holder[0], api));
		return FitDialog.show(holder[0]);
	}

	// ---------------------------------------------------------------- cho test

	ReceiptLines plan() {
		return plan;
	}
}
