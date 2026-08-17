package com.omegabook.fx.ui;

import atlantafx.base.controls.ModalPane;
import javafx.beans.value.ChangeListener;
import javafx.geometry.Pos;
import javafx.geometry.Side;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

/**
 * Ngăn kéo bên phải (chi tiết, sửa nhanh) trên lớp phủ {@link ModalPane} của cửa sổ chính. ESC, bấm ra ngoài hoặc nút X
 * để đóng. Mỗi lúc chỉ có một ngăn kéo.
 */
public final class Drawer {

	public static final double DEFAULT_WIDTH = 480;

	private final VBox panel;
	private final Label title = Ui.label("", "ob-drawer-title");
	private final HBox footer = new HBox();
	private Runnable onClosed = () -> {
	};
	private ChangeListener<Boolean> displayListener;
	private ChangeListener<Node> contentListener;
	private boolean open;

	private Drawer(String titleText, Node body, double width, Node... footerNodes) {
		title.setText(titleText);
		Button close = Ui.iconButton(Icons.CLOSE, "Đóng (Esc)");
		close.setOnAction(e -> close());
		HBox header = new HBox(title, Ui.spacer(), close);
		header.getStyleClass().add("ob-drawer-header");
		ScrollPane scroll = new ScrollPane(body);
		scroll.setFitToWidth(true);
		scroll.getStyleClass().add("ob-scroll");
		VBox bodyBox = new VBox(scroll);
		bodyBox.getStyleClass().add("ob-drawer-body");
		VBox.setVgrow(scroll, Priority.ALWAYS);
		VBox.setVgrow(bodyBox, Priority.ALWAYS);
		footer.getStyleClass().add("ob-drawer-footer");
		footer.getChildren().addAll(footerNodes);
		Ui.show(footerNodes.length > 0, footer);
		panel = new VBox(header, bodyBox, footer);
		panel.getStyleClass().addAll("ob-drawer", "elevation-2");
		panel.setId("drawer");
		panel.setPrefWidth(width);
		panel.setMaxWidth(width);
		panel.setMaxHeight(Double.MAX_VALUE);
	}

	/** Mở ngăn kéo; nút ở {@code footer} xếp bên phải dưới cùng. */
	public static Drawer open(String title, Node body, Node... footer) {
		return open(title, body, DEFAULT_WIDTH, footer);
	}

	public static Drawer open(String title, Node body, double width, Node... footer) {
		Drawer drawer = new Drawer(title, body, width, footer);
		drawer.show();
		return drawer;
	}

	private void show() {
		ModalPane modal = Overlays.modal();
		if (modal == null) {
			return;
		}
		panel.prefHeightProperty().bind(modal.heightProperty());
		modal.setAlignment(Pos.CENTER_RIGHT);
		modal.usePredefinedTransitionFactories(Side.RIGHT, Motion.NORMAL, Motion.FAST);
		if (!Motion.enabled()) {
			Overlays.noTransitions();
		}
		modal.show(panel);
		open = true;
		displayListener = (obs, old, display) -> {
			if (!display || modal.getContent() != panel) {
				finish(modal);
			}
		};
		modal.displayProperty().addListener(displayListener);
		contentListener = (obs, old, content) -> {
			if (content != panel) {
				finish(modal);
			}
		};
		modal.contentProperty().addListener(contentListener);
	}

	private void finish(ModalPane modal) {
		if (!open) {
			return;
		}
		open = false;
		modal.displayProperty().removeListener(displayListener);
		modal.contentProperty().removeListener(contentListener);
		panel.prefHeightProperty().unbind();
		onClosed.run();
	}

	public void close() {
		ModalPane modal = Overlays.modal();
		if (open && modal != null && modal.getContent() == panel) {
			modal.hide(true);
		}
		if (modal != null) {
			finish(modal);
		}
	}

	public boolean isOpen() {
		return open;
	}

	public void setTitle(String text) {
		title.setText(text);
	}

	public void setOnClosed(Runnable action) {
		onClosed = action == null ? () -> {
		} : action;
	}

	public Node node() {
		return panel;
	}
}
