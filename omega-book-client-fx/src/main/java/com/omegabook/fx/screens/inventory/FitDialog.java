package com.omegabook.fx.screens.inventory;

import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.function.Supplier;

import com.omegabook.fx.view.FormDialog;

import javafx.application.Platform;
import javafx.geometry.Rectangle2D;
import javafx.scene.Node;
import javafx.scene.control.Dialog;
import javafx.scene.control.DialogPane;
import javafx.stage.Screen;
import javafx.stage.Window;

/**
 * Cửa sổ hộp thoại tự cao lên khi nội dung cao thêm (dòng báo lỗi ở đầu, lời nhắn dưới ô), để nút xác nhận không bị
 * cắt; chỉ nới ra, không vượt quá màn hình. Hộp thoại chứng từ (nhiều dòng hàng) kéo giãn được.
 */
public final class FitDialog {

	private FitDialog() {
	}

	/** Như {@link FormDialog#show} nhưng cửa sổ tự cao lên theo nội dung và kéo giãn được. */
	public static <T> Optional<T> show(Node owner, String title, Node content, String okText,
			Supplier<Callable<T>> submit) {
		return show(FormDialog.create(owner, title, content, okText, submit));
	}

	public static <T> Optional<T> show(FormDialog<T> form) {
		return install(form.dialog()).showAndWait();
	}

	public static <D extends Dialog<?>> D install(D dialog) {
		dialog.setResizable(true);
		DialogPane pane = dialog.getDialogPane();
		pane.needsLayoutProperty().addListener((obs, was, now) -> {
			if (!now) {
				Platform.runLater(() -> grow(pane));
			}
		});
		return dialog;
	}

	private static void grow(DialogPane pane) {
		Window window = pane.getScene() == null ? null : pane.getScene().getWindow();
		if (window == null || !window.isShowing()) {
			return;
		}
		double needed = pane.prefHeight(pane.getWidth());
		double extra = needed - pane.getScene().getHeight();
		if (extra <= 1) {
			return;
		}
		Rectangle2D screen = Screen.getScreensForRectangle(window.getX(), window.getY(), window.getWidth(),
				window.getHeight()).stream().findFirst().orElse(Screen.getPrimary()).getVisualBounds();
		double height = Math.min(window.getHeight() + extra, screen.getHeight());
		if (height > window.getHeight() + 1) {
			window.setHeight(height);
			if (window.getY() + height > screen.getMaxY()) {
				window.setY(Math.max(screen.getMinY(), screen.getMaxY() - height));
			}
		}
	}
}
