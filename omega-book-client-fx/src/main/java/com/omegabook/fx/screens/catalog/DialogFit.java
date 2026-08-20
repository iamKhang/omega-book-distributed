package com.omegabook.fx.screens.catalog;

import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.function.Supplier;

import com.omegabook.fx.view.FormDialog;

import javafx.application.Platform;
import javafx.scene.Node;
import javafx.geometry.Rectangle2D;
import javafx.scene.control.Dialog;
import javafx.scene.control.DialogPane;
import javafx.stage.Screen;
import javafx.stage.Window;

/**
 * Cửa sổ hộp thoại tự cao lên khi nội dung cao thêm (lời nhắn lỗi dưới từng ô, dòng báo lỗi ở đầu), để nút xác nhận
 * không bị cắt khỏi cửa sổ. Chỉ nới ra, không thu lại, và không vượt quá màn hình.
 */
public final class DialogFit {

	private DialogFit() {
	}

	/** Như {@link FormDialog#show} nhưng cửa sổ tự cao lên theo nội dung. */
	public static <T> Optional<T> show(Node owner, String title, Node content, String okText,
			Supplier<Callable<T>> submit) {
		return install(FormDialog.create(owner, title, content, okText, submit).dialog()).showAndWait();
	}

	public static <D extends Dialog<?>> D install(D dialog) {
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
		// Gốc của cảnh có thể lớn hơn cửa sổ (phần thừa bị cắt): so với chiều cao cảnh, không phải của DialogPane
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
