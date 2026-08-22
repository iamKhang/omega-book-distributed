package com.omegabook.fx.screens.inventory;

import com.omegabook.fx.view.Filter;

import javafx.scene.Node;
import javafx.scene.control.TextField;

/** Ô lọc chữ nhỏ trên thanh công cụ (ví dụ mã chứng từ của thẻ kho): Enter để lọc. */
public final class TextFilter implements Filter {

	private final TextField field = new TextField();
	private Runnable onChange = () -> {
	};

	public TextFilter(String id, String prompt, double width) {
		field.setId(id);
		field.setPromptText(prompt);
		field.setPrefWidth(width);
		field.getStyleClass().add("ob-search");
		field.setOnAction(e -> onChange.run());
	}

	@Override
	public Node node() {
		return field;
	}

	/** Chữ đã bỏ khoảng trắng, {@code null} nếu trống. */
	@Override
	public String value() {
		String text = field.getText() == null ? "" : field.getText().trim();
		return text.isEmpty() ? null : text;
	}

	@Override
	public boolean active() {
		return value() != null;
	}

	@Override
	public void reset() {
		field.clear();
	}

	@Override
	public void setOnChange(Runnable action) {
		onChange = action == null ? () -> {
		} : action;
	}

	public void setText(String text) {
		field.setText(text == null ? "" : text);
	}

	public TextField field() {
		return field;
	}
}
