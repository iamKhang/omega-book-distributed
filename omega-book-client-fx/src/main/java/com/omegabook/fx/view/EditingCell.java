package com.omegabook.fx.view;

import javafx.scene.control.TableCell;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;
import javafx.util.StringConverter;

/**
 * Ô bảng sửa được bằng ô chữ: Enter hoặc rời ô là ghi (ô có sẵn của JavaFX bỏ mất giá trị khi rời ô), Esc là bỏ.
 * Giá trị không đọc được thì giữ giá trị cũ.
 */
public class EditingCell<S, V> extends TableCell<S, V> {

	private final StringConverter<V> converter;
	private final String styleClass;
	private TextField field;

	public EditingCell(StringConverter<V> converter, String styleClass) {
		this.converter = converter;
		this.styleClass = styleClass;
		if (styleClass != null) {
			getStyleClass().add(styleClass);
		}
	}

	@Override
	public void startEdit() {
		if (!isEditable() || !getTableView().isEditable() || !getTableColumn().isEditable()) {
			return;
		}
		super.startEdit();
		if (!isEditing()) {
			return;
		}
		if (field == null) {
			field = new TextField();
			if ("money".equals(styleClass) || "number".equals(styleClass)) {
				field.setAlignment(javafx.geometry.Pos.CENTER_RIGHT);
			}
			field.setOnAction(e -> commit());
			field.setOnKeyPressed(e -> {
				if (e.getCode() == KeyCode.ESCAPE) {
					cancelEdit();
					e.consume();
				}
			});
			field.focusedProperty().addListener((obs, old, focused) -> {
				if (!focused && isEditing()) {
					commit();
				}
			});
		}
		field.setText(converter.toString(getItem()));
		setText(null);
		setGraphic(field);
		field.selectAll();
		field.requestFocus();
	}

	private void commit() {
		V value;
		try {
			value = converter.fromString(field.getText());
		} catch (RuntimeException e) {
			value = null;
		}
		if (value == null && !field.getText().isBlank()) {
			cancelEdit();
			return;
		}
		commitEdit(value);
	}

	@Override
	public void cancelEdit() {
		super.cancelEdit();
		setText(converter.toString(getItem()));
		setGraphic(null);
	}

	@Override
	protected void updateItem(V item, boolean empty) {
		super.updateItem(item, empty);
		if (empty) {
			setText(null);
			setGraphic(null);
		} else if (isEditing() && field != null) {
			field.setText(converter.toString(item));
			setText(null);
			setGraphic(field);
		} else {
			setText(converter.toString(item));
			setGraphic(null);
		}
	}
}
