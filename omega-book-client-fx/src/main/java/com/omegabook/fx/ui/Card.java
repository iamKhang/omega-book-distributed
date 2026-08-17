package com.omegabook.fx.ui;

import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

/** Thẻ: bề mặt bo góc 12 có viền, tiêu đề (tuỳ chọn) và nút ở góc phải đầu thẻ. */
public class Card extends VBox {

	private final HBox header = new HBox(Ui.SPACE_2);
	private final Label title = Ui.label("", "ob-card-title");
	private final Label subtitle = Ui.label("", "ob-card-subtitle");

	public Card() {
		getStyleClass().add("ob-card");
		header.setAlignment(Pos.CENTER_LEFT);
		VBox titles = new VBox(2, title, subtitle);
		header.getChildren().addAll(titles, Ui.spacer());
		Ui.show(false, header, subtitle);
		getChildren().add(header);
	}

	public Card(String titleText) {
		this();
		setTitle(titleText);
	}

	public Card(String titleText, String subtitleText) {
		this(titleText);
		setSubtitle(subtitleText);
	}

	public final void setTitle(String text) {
		title.setText(text);
		Ui.show(text != null && !text.isEmpty(), header);
	}

	public final void setSubtitle(String text) {
		subtitle.setText(text);
		Ui.show(text != null && !text.isEmpty(), subtitle);
	}

	/** Thêm nút, nhãn vào góc phải đầu thẻ. */
	public Card actions(Node... nodes) {
		header.getChildren().addAll(nodes);
		Ui.show(true, header);
		return this;
	}

	/** Thêm nội dung (giãn theo chiều cao nếu {@code grow}). */
	public Card body(Node content, boolean grow) {
		getChildren().add(content);
		if (grow) {
			VBox.setVgrow(content, Priority.ALWAYS);
		}
		return this;
	}

	public Card body(Node content) {
		return body(content, false);
	}

	/** Không viền (thẻ nằm trên thẻ khác). */
	public Card flat() {
		getStyleClass().add("flat");
		return this;
	}

	/** Bóng đổ nhẹ (thẻ nổi). */
	public Card raised() {
		getStyleClass().add("elevation-1");
		return this;
	}
}
