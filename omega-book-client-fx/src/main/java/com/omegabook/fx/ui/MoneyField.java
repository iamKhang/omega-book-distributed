package com.omegabook.fx.ui;

import java.util.function.UnaryOperator;

import com.omegabook.client.format.Formats;

import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.geometry.Pos;
import javafx.scene.control.TextField;
import javafx.scene.control.TextFormatter;

/**
 * Ô nhập số tiền (đồng, không có phần lẻ): chỉ nhận chữ số và dấu ngăn cách, rời ô thì hiện lại dạng
 * {@code 1.234.000}. {@link #valueProperty()} là số đã đọc, {@code null} khi trống hoặc sai. Dùng với
 * {@code integer = true} cho số lượng.
 */
public class MoneyField extends TextField {

	private final ObjectProperty<Double> value = new SimpleObjectProperty<>();
	private boolean updating;

	public MoneyField() {
		getStyleClass().add("ob-money-field");
		setAlignment(Pos.CENTER_RIGHT);
		setPromptText("0");
		UnaryOperator<TextFormatter.Change> filter = change -> change.getControlNewText()
				.matches("[0-9., \\u00a0₫đ-]*") ? change : null;
		setTextFormatter(new TextFormatter<>(filter));
		textProperty().addListener((obs, old, text) -> {
			if (!updating) {
				value.set(Formats.parseMoney(text));
			}
		});
		focusedProperty().addListener((obs, old, focused) -> {
			if (!focused) {
				reformat();
			}
		});
		value.addListener((obs, old, number) -> {
			if (!updating && !isFocused()) {
				reformat();
			}
		});
	}

	public final ObjectProperty<Double> valueProperty() {
		return value;
	}

	public final Double getValue() {
		return value.get();
	}

	public final void setValue(Double number) {
		value.set(number);
		reformat();
	}

	private void reformat() {
		Double number = value.get();
		updating = true;
		try {
			setText(number == null ? "" : Formats.plainMoney(number));
		} finally {
			updating = false;
		}
	}
}
