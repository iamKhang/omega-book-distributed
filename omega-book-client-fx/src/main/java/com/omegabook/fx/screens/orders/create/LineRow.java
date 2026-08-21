package com.omegabook.fx.screens.orders.create;

import java.util.function.IntConsumer;

import com.omegabook.client.format.Formats;
import com.omegabook.common.dto.returns.ReturnableLineDto;
import com.omegabook.fx.screens.orders.OrderParts;
import com.omegabook.fx.ui.Tone;
import com.omegabook.fx.ui.Ui;

import atlantafx.base.theme.Styles;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.Spinner;
import javafx.scene.control.SpinnerValueFactory.IntegerSpinnerValueFactory;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

/**
 * Một sản phẩm trong hoá đơn ở bước "Hàng trả": thông tin đã mua/còn lại, ô "SL trả", ô "Nguyên vẹn" (nhập lại kho),
 * số hàng lỗi và tiền hoàn ước tính. Giá trị thật nằm ở {@link ReturnDraft}; hàng này chỉ hiện và báo thay đổi.
 */
final class LineRow extends HBox {

	private final ReturnableLineDto line;
	private final IntegerSpinnerValueFactory quantityValues;
	private final IntegerSpinnerValueFactory restockValues;
	private final Spinner<Integer> quantity;
	private final Spinner<Integer> restock;
	private final Label damaged = Ui.label("", "orders-damaged");
	private final Label amount = Ui.label("", "orders-line-amount");
	private final Button all = new Button("Trả hết");
	private boolean updating;

	LineRow(ReturnableLineDto line, boolean editable, IntConsumer onQuantity, IntConsumer onRestock,
			Runnable onAll) {
		this.line = line;
		getStyleClass().add("orders-line");
		setId("return-line-" + line.productId());

		Label name = Ui.label(line.productName(), "orders-line-name");
		name.setWrapText(true);
		Label meta = Ui.label(line.productId() + " · Đã mua " + line.purchasedQuantity() + " · Đã đổi trả "
				+ line.returnedQuantity() + " · Còn lại " + line.remainingQuantity(), "orders-line-meta");
		meta.setId("return-remaining-" + line.productId());
		Label price = Ui.label("Đơn giá " + Formats.money(line.unitPrice()) + " · hoàn khoảng "
				+ Formats.money(line.unitRefund()) + "/SP", "orders-line-meta");
		HBox badges = OrderParts.badges();
		if (line.promotionName() != null) {
			badges.getChildren().add(OrderParts.badge(line.promotionName(), Tone.ACCENT));
		}
		if (line.defectExchangeOnly()) {
			badges.getChildren().add(OrderParts.badge("Chỉ đổi hàng lỗi 1-1", Tone.WARNING));
		}
		if (line.remainingQuantity() <= 0) {
			badges.getChildren().add(OrderParts.badge("Đã đổi trả hết", Tone.NEUTRAL));
		}
		VBox info = new VBox(2, name, meta, price);
		if (!badges.getChildren().isEmpty()) {
			info.getChildren().add(badges);
		}
		info.setMaxWidth(Double.MAX_VALUE);
		HBox.setHgrow(info, Priority.ALWAYS);

		int max = Math.max(0, line.remainingQuantity());
		quantityValues = new IntegerSpinnerValueFactory(0, max, 0);
		restockValues = new IntegerSpinnerValueFactory(0, max, 0);
		quantity = spinner(quantityValues, "return-qty-" + line.productId());
		restock = spinner(restockValues, "return-intact-" + line.productId());
		quantity.valueProperty().addListener((obs, old, value) -> {
			if (!updating && value != null) {
				onQuantity.accept(value);
			}
		});
		restock.valueProperty().addListener((obs, old, value) -> {
			if (!updating && value != null) {
				onRestock.accept(value);
			}
		});
		damaged.setId("return-damaged-" + line.productId());
		amount.setId("return-amount-" + line.productId());
		all.setId("return-all-" + line.productId());
		all.getStyleClass().addAll(Styles.SMALL, Styles.FLAT);
		all.setOnAction(e -> onAll.run());

		boolean lineEditable = editable && line.remainingQuantity() > 0;
		quantity.setDisable(!lineEditable);
		restock.setDisable(!lineEditable || line.defectExchangeOnly());
		all.setDisable(!lineEditable);
		if (line.defectExchangeOnly()) {
			restock.setTooltip(new Tooltip("Hàng khuyến mãi không đổi trả: hàng trả vào kho hàng lỗi"));
		}
		if (!lineEditable) {
			getStyleClass().add("disabled");
		}
		VBox quantityBox = field("SL trả", quantity, all);
		VBox restockBox = field("Nguyên vẹn", restock, damaged);
		getChildren().addAll(info, quantityBox, restockBox, amount);
		set(0, 0);
	}

	private static Spinner<Integer> spinner(IntegerSpinnerValueFactory values, String id) {
		Spinner<Integer> spinner = new Spinner<>(values);
		spinner.setEditable(true);
		spinner.setId(id);
		spinner.getStyleClass().add(Spinner.STYLE_CLASS_SPLIT_ARROWS_HORIZONTAL);
		// Gõ số rồi rời ô (không bấm Enter) vẫn nhận giá trị; chữ sai thì về giá trị cũ
		spinner.focusedProperty().addListener((obs, was, focused) -> {
			if (!focused) {
				commit(spinner);
			}
		});
		return spinner;
	}

	static void commit(Spinner<Integer> spinner) {
		String text = spinner.getEditor().getText();
		Integer value = Formats.parseInt(text);
		IntegerSpinnerValueFactory values = (IntegerSpinnerValueFactory) spinner.getValueFactory();
		if (value == null) {
			spinner.getEditor().setText(String.valueOf(values.getValue()));
			return;
		}
		int clamped = Math.max(values.getMin(), Math.min(values.getMax(), value));
		values.setValue(clamped);
		spinner.getEditor().setText(String.valueOf(values.getValue()));
	}

	private static VBox field(String label, javafx.scene.Node control, javafx.scene.Node below) {
		VBox box = new VBox(2, Ui.label(label, "orders-line-field-label"), control, below);
		box.getStyleClass().add("orders-line-field");
		return box;
	}

	/** Hiện số lượng của dòng (không báo thay đổi). */
	void set(int quantityValue, int restockValue) {
		updating = true;
		try {
			quantityValues.setValue(quantityValue);
			restockValues.setValue(restockValue);
			quantity.getEditor().setText(String.valueOf(quantityValue));
			restock.getEditor().setText(String.valueOf(restockValue));
		} finally {
			updating = false;
		}
		int broken = quantityValue - restockValue;
		damaged.setText(quantityValue == 0 ? "" : broken == 0 ? "Không có hàng lỗi" : "Hàng lỗi: " + broken);
		damaged.getStyleClass().remove("text-muted");
		if (broken == 0) {
			damaged.getStyleClass().add("text-muted");
		}
		amount.setText(quantityValue == 0 ? ""
				: line.defectExchangeOnly() ? "Đổi 1-1" : "≈ " + Formats.money(line.unitRefund() * quantityValue));
		getStyleClass().remove("selected");
		if (quantityValue > 0) {
			getStyleClass().add("selected");
		}
	}

	ReturnableLineDto line() {
		return line;
	}

	Spinner<Integer> quantitySpinner() {
		return quantity;
	}

	Spinner<Integer> restockSpinner() {
		return restock;
	}
}
