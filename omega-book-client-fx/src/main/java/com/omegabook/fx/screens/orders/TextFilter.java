package com.omegabook.fx.screens.orders;

import org.kordamp.ikonli.Ikon;

import com.omegabook.fx.ui.Icons;
import com.omegabook.fx.view.Filter;

import atlantafx.base.controls.CustomTextField;
import javafx.animation.PauseTransition;
import javafx.scene.Node;
import javafx.util.Duration;

/**
 * Bộ lọc dạng ô chữ thứ hai trên thanh công cụ của danh sách (ví dụ "Khách hàng" bên cạnh ô tìm mã hoá đơn): gõ xong
 * (dừng 400 ms) hoặc Enter thì tìm lại.
 */
public final class TextFilter implements Filter {

	private final CustomTextField field = new CustomTextField();
	private final PauseTransition debounce = new PauseTransition(Duration.millis(400));
	private Runnable onChange = () -> {
	};
	private boolean silent;

	public TextFilter(String id, String prompt, Ikon icon) {
		field.setId(id);
		field.setPromptText(prompt);
		if (icon != null) {
			field.setLeft(Icons.of(icon));
		}
		field.getStyleClass().add("orders-text-filter");
		field.textProperty().addListener((obs, old, text) -> {
			if (!silent) {
				debounce.playFromStart();
			}
		});
		debounce.setOnFinished(e -> onChange.run());
		field.setOnAction(e -> {
			debounce.stop();
			onChange.run();
		});
	}

	@Override
	public Node node() {
		return field;
	}

	@Override
	public String value() {
		String text = field.getText();
		return text == null || text.isBlank() ? null : text.trim();
	}

	@Override
	public boolean active() {
		return value() != null;
	}

	@Override
	public void reset() {
		silent = true;
		try {
			field.clear();
		} finally {
			silent = false;
		}
		debounce.stop();
	}

	@Override
	public void setOnChange(Runnable action) {
		onChange = action == null ? () -> {
		} : action;
	}

	public CustomTextField field() {
		return field;
	}
}
