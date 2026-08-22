package com.omegabook.fx.screens.purchasing;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Callable;

import com.omegabook.client.api.OmegaBookApi;
import com.omegabook.client.format.Formats;
import com.omegabook.common.dto.catalog.SupplierDto;
import com.omegabook.common.dto.purchasing.PurchaseOrderDto;
import com.omegabook.common.dto.purchasing.PurchaseOrderRequest;
import com.omegabook.common.dto.purchasing.ReorderSuggestionDto;
import com.omegabook.fx.concurrent.Tasks;
import com.omegabook.fx.screens.inventory.FitDialog;
import com.omegabook.fx.screens.inventory.StockParts;
import com.omegabook.fx.screens.inventory.StockStyles;
import com.omegabook.fx.ui.Icons;
import com.omegabook.fx.ui.Toasts;
import com.omegabook.fx.ui.Tone;
import com.omegabook.fx.ui.Ui;
import com.omegabook.fx.view.Choice;
import com.omegabook.fx.view.ChoiceField;
import com.omegabook.fx.view.FormDialog;
import com.omegabook.fx.view.LineEditor;

import javafx.collections.ListChangeListener;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

/**
 * Lập hoặc sửa đơn đặt hàng nháp (thay {@code PurchaseOrderEditor} của Swing): chọn nhà cung cấp (hiện chiết khấu và
 * số ngày nợ), thêm dòng theo mã sản phẩm/ISBN/mã vạch hoặc từ gợi ý hàng sắp hết, sửa số lượng, chiết khấu, giá nhập
 * ngay trên dòng; tổng tiền dự kiến hiện cỡ lớn. Giá mặc định: xem {@link PurchaseCosts}.
 */
final class PurchaseOrderEditor {

	private final OmegaBookApi api;
	private final ChoiceField<SupplierDto> supplier;
	private final Label terms = Ui.label("", "ob-terms");
	private final TextField note = new TextField();
	private final Button suggest = Ui.button("Thêm hàng sắp hết (gợi ý)", Icons.STOCK_LOW);
	private final LineEditor lines = new LineEditor(LineEditor.Option.PURCHASE_COST);
	private final Label total = Ui.label("", "ob-total-value");
	private final Label count = Ui.label("", "ob-total-value");
	private SupplierDto current;
	private FormDialog<PurchaseOrderDto> form;

	PurchaseOrderEditor(OmegaBookApi api, List<SupplierDto> suppliers, PurchaseOrderDto existing) {
		this.api = api;
		List<Choice<SupplierDto>> choices = new ArrayList<>();
		for (SupplierDto item : suppliers) {
			choices.add(new Choice<>(item.supplierId() + " - " + item.name(), item));
		}
		supplier = new ChoiceField<>(choices);
		supplier.setId("po-supplier");
		note.setId("po-note");
		note.setPromptText("Ghi chú cho nhà cung cấp hoặc người nhận hàng");
		suggest.setId("po-suggest");
		total.setId("po-total");
		count.setId("po-count");
		if (existing != null) {
			supplier.getItems().stream().filter(c -> c.value().supplierId().equals(existing.supplierId()))
					.findFirst().ifPresent(supplier::setValue);
			note.setText(StockParts.text(existing.note()));
		}
		current = supplier.selectedValue();
		terms.setText(PurchaseCosts.terms(current));
		if (existing != null) {
			PurchaseCosts.rowsOf(existing).forEach(lines::add);
		}
		lines.onAdded(row -> PurchaseCosts.applyDefault(row, current));
		supplier.valueProperty().addListener((obs, old, now) -> supplierChanged());
		suggest.setOnAction(e -> addSuggestions());
		lines.table().getItems().addListener((ListChangeListener<LineEditor.Row>) c -> updateTotal());
		updateTotal();
	}

	private void supplierChanged() {
		SupplierDto previous = current;
		current = supplier.selectedValue();
		terms.setText(PurchaseCosts.terms(current));
		PurchaseCosts.supplierChanged(lines.rows(), previous, current);
		lines.table().refresh();
		updateTotal();
	}

	private void updateTotal() {
		List<LineEditor.Row> rows = lines.rows();
		total.setText(Formats.money(PurchaseCosts.total(rows)));
		count.setText(rows.size() + " SP · " + Formats.number(PurchaseCosts.quantity(rows)) + " cái");
	}

	private void addSuggestions() {
		Tasks.call(api::reorderSuggestions).disable(suggest).onSuccess(this::applySuggestions)
				.onError(error -> form.error(Toasts.message(error))).start();
	}

	private void applySuggestions(List<ReorderSuggestionDto> suggestions) {
		int added = 0;
		for (ReorderSuggestionDto suggestion : suggestions) {
			if (lines.contains(suggestion.productId())) {
				continue;
			}
			lines.add(PurchaseCosts.rowOf(suggestion));
			added++;
		}
		if (added == 0) {
			form.error(suggestions.isEmpty() ? "Không có sản phẩm nào dưới tồn tối thiểu"
					: "Các sản phẩm gợi ý đã có trong đơn");
		} else {
			Toasts.info("Đã thêm " + added + " sản phẩm sắp hết hàng");
		}
	}

	private Node content() {
		VBox supplierBox = StockParts.field("Nhà cung cấp", supplier);
		supplierBox.getChildren().add(terms);
		supplier.setPrefWidth(340);
		VBox noteBox = StockParts.field("Ghi chú", note);
		HBox.setHgrow(noteBox, Priority.ALWAYS);
		HBox header = new HBox(Ui.SPACE_4, supplierBox, noteBox);
		header.getStyleClass().add("ob-form-row");
		VBox totalBox = new VBox(Ui.label("Tổng tiền dự kiến", "ob-total-label"), total);
		totalBox.getStyleClass().addAll("ob-total", Tone.ACCENT.styleClass());
		VBox countBox = new VBox(Ui.label("Số dòng, số lượng", "ob-total-label"), count);
		countBox.getStyleClass().addAll("ob-total", "small");
		HBox bar = StockParts.totalBar(totalBox, countBox, Ui.spacer(), suggest);
		lines.setPrefHeight(360);
		VBox.setVgrow(lines, Priority.ALWAYS);
		VBox box = new VBox(Ui.SPACE_3, header, lines, StockParts.note(
				"Sách: giá nhập theo chiết khấu % trên giá bìa (mặc định của nhà cung cấp). Văn phòng phẩm: giá nhập "
						+ "theo giá vốn hiện tại. Sửa chiết khấu hoặc giá nhập ngay trên dòng; server tính lại khi lưu."),
				bar);
		box.getStyleClass().add("ob-doc-form");
		box.setPrefWidth(1040);
		return StockStyles.apply(box);
	}

	private Callable<PurchaseOrderDto> submit(PurchaseOrderDto existing) {
		SupplierDto selected = supplier.selectedValue();
		if (selected == null) {
			form.error("Chưa chọn nhà cung cấp");
			return null;
		}
		String problem = lines.validateRows();
		if (problem != null) {
			form.error(problem);
			return null;
		}
		PurchaseOrderRequest request = PurchaseCosts.request(selected.supplierId(), note.getText(), lines.rows());
		return existing == null ? () -> api.createPurchaseOrder(request)
				: () -> api.updatePurchaseOrder(existing.purchaseOrderId(), request);
	}

	/** Mở hộp thoại; đơn đã lưu (nháp), rỗng nếu đóng. */
	static Optional<PurchaseOrderDto> open(Node owner, OmegaBookApi api, List<SupplierDto> suppliers,
			PurchaseOrderDto existing) {
		if (suppliers.isEmpty()) {
			Toasts.warning("Chưa có nhà cung cấp nào, hãy thêm nhà cung cấp trước");
			return Optional.empty();
		}
		PurchaseOrderEditor editor = new PurchaseOrderEditor(api, suppliers, existing);
		String title = existing == null ? "Lập đơn đặt hàng" : "Sửa đơn đặt hàng " + existing.purchaseOrderId();
		editor.form = FormDialog.create(owner, title, editor.content(), "Lưu nháp", () -> editor.submit(existing));
		return FitDialog.show(editor.form);
	}

	LineEditor lines() {
		return lines;
	}
}
