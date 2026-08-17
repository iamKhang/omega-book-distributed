package com.omegabook.fx.view;

import com.omegabook.fx.ui.Ui;

import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

/** Lưới thông tin chung của một chứng từ: nhãn nhỏ màu phụ phía trên, giá trị đậm phía dưới, hai cột. */
public final class DetailGrid extends GridPane {

	private int count;

	public DetailGrid() {
		getStyleClass().add("ob-detail-grid");
		ColumnConstraints column = new ColumnConstraints();
		column.setPercentWidth(50);
		column.setHgrow(Priority.ALWAYS);
		getColumnConstraints().addAll(column, column);
	}

	public DetailGrid field(String label, String value) {
		Label valueLabel = Ui.label(value == null || value.isEmpty() ? "—" : value, "ob-detail-value");
		return field(label, valueLabel);
	}

	public DetailGrid field(String label, Node value) {
		VBox cell = new VBox(2, Ui.label(label, "ob-detail-label"), value);
		add(cell, count % 2, count / 2);
		count++;
		return this;
	}

	/** Một ô chiếm cả hai cột (ghi chú, lí do). */
	public DetailGrid wide(String label, String value) {
		if (count % 2 == 1) {
			count++;
		}
		Label valueLabel = Ui.label(value == null || value.isEmpty() ? "—" : value, "ob-detail-value");
		VBox cell = new VBox(2, Ui.label(label, "ob-detail-label"), valueLabel);
		add(cell, 0, count / 2, 2, 1);
		count += 2;
		return this;
	}
}
