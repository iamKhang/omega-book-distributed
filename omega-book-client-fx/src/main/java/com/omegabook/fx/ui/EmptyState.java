package com.omegabook.fx.ui;

import org.kordamp.ikonli.Ikon;

import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

/** Trạng thái rỗng: hình minh hoạ (icon lớn trong vòng tròn màu nhấn nhạt), tiêu đề, lời giải thích, nút hành động. */
public final class EmptyState extends VBox {

	private final Label title = Ui.label("", "ob-empty-title");
	private final Label text = Ui.label("", "ob-empty-text");
	private final StackPane icon = new StackPane();

	public EmptyState(Ikon ikon, String titleText, String description) {
		getStyleClass().add("ob-empty");
		icon.getStyleClass().add("ob-empty-icon");
		text.setWrapText(true);
		text.setMaxWidth(420);
		getChildren().addAll(icon, title, text);
		set(ikon, titleText, description);
	}

	public void set(Ikon ikon, String titleText, String description) {
		icon.getChildren().setAll(Icons.of(ikon == null ? Icons.EMPTY : ikon));
		title.setText(titleText);
		text.setText(description);
		Ui.show(description != null && !description.isEmpty(), text);
	}

	/** Thêm nút hành động (ví dụ "Thêm sản phẩm", "Xoá bộ lọc"). */
	public EmptyState action(Button button) {
		getChildren().add(button);
		return this;
	}

	public String title() {
		return title.getText();
	}
}
