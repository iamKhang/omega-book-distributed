package com.omegabook.fx.screens.sales.cash;

import java.util.ArrayList;
import java.util.List;

import com.omegabook.client.format.Formats;
import com.omegabook.common.dto.cash.CashCountLine;
import com.omegabook.common.dto.cash.Denominations;
import com.omegabook.fx.ui.Ui;

import javafx.geometry.HPos;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.control.TextFormatter;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.VBox;

/**
 * Đếm tiền theo mệnh giá (mở ca, nộp tiền, kết ca): mỗi mệnh giá một ô số tờ (chỉ nhận chữ số, Enter hoặc ↓ sang ô
 * dưới, ↑ lên ô trên), thành tiền và tổng cộng tự tính.
 */
public final class CashCountEditor extends VBox {

	private final GridPane grid = new GridPane();
	private final List<TextField> fields = new ArrayList<>();
	private final List<Label> amounts = new ArrayList<>();
	private final Label total = Ui.label("", "ob-cash-total");
	private final List<Runnable> listeners = new ArrayList<>();

	public CashCountEditor() {
		super(Ui.SPACE_2);
		setId("cash-count");
		grid.getStyleClass().add("ob-cash-count");
		grid.add(Ui.label("Mệnh giá", "ob-field-label"), 0, 0);
		grid.add(Ui.label("Số tờ", "ob-field-label"), 1, 0);
		grid.add(Ui.label("Thành tiền", "ob-field-label"), 2, 0);
		List<Integer> values = Denominations.VALUES;
		for (int i = 0; i < values.size(); i++) {
			int denomination = values.get(i);
			Label label = Ui.label(Formats.money(denomination), "ob-denom-label");
			TextField field = new TextField();
			field.setId("count-" + denomination);
			field.setPromptText("0");
			field.setAccessibleText("Số tờ " + Formats.money(denomination));
			field.setTextFormatter(new TextFormatter<>(change -> change.getControlNewText().matches("\\d{0,6}")
					? change : null));
			int index = i;
			field.textProperty().addListener((obs, old, text) -> recalculate());
			field.setOnKeyPressed(e -> {
				if (e.getCode() == KeyCode.ENTER || e.getCode() == KeyCode.DOWN) {
					if (index + 1 < fields.size()) {
						fields.get(index + 1).requestFocus();
						e.consume();
					}
				} else if (e.getCode() == KeyCode.UP && index > 0) {
					fields.get(index - 1).requestFocus();
					e.consume();
				}
			});
			Label amount = Ui.label(Formats.money(0), "ob-cash-amount");
			GridPane.setHalignment(label, HPos.RIGHT);
			GridPane.setHalignment(amount, HPos.RIGHT);
			grid.add(label, 0, i + 1);
			grid.add(field, 1, i + 1);
			grid.add(amount, 2, i + 1);
			fields.add(field);
			amounts.add(amount);
		}
		total.setId("cash-count-total");
		getChildren().addAll(grid, total);
		recalculate();
	}

	/** Gọi lại khi số đếm thay đổi (để cập nhật các ô phụ thuộc tổng tiền). */
	public void onChange(Runnable listener) {
		listeners.add(listener);
	}

	/** Các mệnh giá có số tờ lớn hơn 0. */
	public List<CashCountLine> lines() {
		List<CashCountLine> lines = new ArrayList<>();
		for (int i = 0; i < fields.size(); i++) {
			int quantity = quantity(i);
			if (quantity > 0) {
				lines.add(new CashCountLine(Denominations.VALUES.get(i), quantity));
			}
		}
		return lines;
	}

	public double total() {
		return Denominations.total(lines());
	}

	/** Đặt số tờ của một mệnh giá (cho test, hoặc điền lại). */
	public void set(int denomination, int quantity) {
		int index = Denominations.VALUES.indexOf(denomination);
		if (index >= 0) {
			fields.get(index).setText(quantity <= 0 ? "" : String.valueOf(quantity));
		}
	}

	public void focusFirst() {
		fields.get(0).requestFocus();
	}

	public TextField field(int denomination) {
		return fields.get(Denominations.VALUES.indexOf(denomination));
	}

	private int quantity(int index) {
		String text = fields.get(index).getText();
		if (text == null || text.isBlank()) {
			return 0;
		}
		try {
			return Integer.parseInt(text.trim());
		} catch (NumberFormatException e) {
			return 0;
		}
	}

	private void recalculate() {
		for (int i = 0; i < fields.size(); i++) {
			amounts.get(i).setText(Formats.money((double) Denominations.VALUES.get(i) * quantity(i)));
		}
		total.setText("Tổng cộng: " + Formats.money(total()));
		listeners.forEach(Runnable::run);
	}
}
