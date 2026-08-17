package com.omegabook.fx.ui;

import atlantafx.base.controls.ModalPane;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

/**
 * Các lớp phủ của cửa sổ chính: {@link ModalPane} của AtlantaFX (ngăn kéo, bảng lệnh, hộp nội dung giữa màn hình) và
 * lớp toast ở góc trên phải. {@link #wrap} dựng gốc cửa sổ một lần lúc mở ứng dụng; các thành phần khác gọi
 * {@link #modal()}, {@link Toasts}. Chỉ dùng trên luồng JavaFX.
 */
public final class Overlays {

	private static ModalPane modal;
	private static VBox toastLayer;

	private Overlays() {
	}

	/** Gốc cửa sổ: {@code content} ở dưới, lớp phủ ở trên. */
	public static StackPane wrap(Node content) {
		modal = new ModalPane();
		modal.setId("app-modal");
		toastLayer = new VBox(Ui.SPACE_2);
		toastLayer.setId("toast-layer");
		toastLayer.setAlignment(Pos.TOP_RIGHT);
		toastLayer.setPadding(new Insets(72, 20, 20, 20));
		toastLayer.setPickOnBounds(false);
		toastLayer.setMouseTransparent(false);
		StackPane root = new StackPane(content, modal, toastLayer);
		root.setId("app-root");
		return root;
	}

	/** Lớp phủ dùng chung; {@code null} trước khi cửa sổ chính được dựng. */
	public static ModalPane modal() {
		return modal;
	}

	static VBox toastLayer() {
		return toastLayer;
	}

	/** Mở một nội dung giữa màn hình trên nền mờ (ESC hoặc bấm ra ngoài để đóng). */
	public static void showCentered(Node content) {
		if (modal == null) {
			return;
		}
		modal.setAlignment(Pos.CENTER);
		modal.usePredefinedTransitionFactories(null);
		if (!Motion.enabled()) {
			noTransitions();
		}
		modal.show(content);
	}

	/** Đóng nội dung đang mở trên lớp phủ. */
	public static void hide() {
		if (modal != null && modal.isDisplay()) {
			modal.hide(true);
		}
	}

	static void noTransitions() {
		modal.setInTransitionFactory(node -> new javafx.animation.PauseTransition(javafx.util.Duration.ZERO));
		modal.setOutTransitionFactory(node -> new javafx.animation.PauseTransition(javafx.util.Duration.ZERO));
	}
}
