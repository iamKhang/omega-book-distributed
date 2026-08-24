package com.omegabook.fx.screens.promotions;

import java.util.Optional;

import com.omegabook.fx.view.FormDialog;

import javafx.application.Platform;
import javafx.geometry.Rectangle2D;
import javafx.scene.control.Dialog;
import javafx.scene.control.DialogPane;
import javafx.stage.Screen;
import javafx.stage.Window;

/**
 * Cửa sổ hộp thoại tự cao lên khi nội dung cao thêm (lời nhắn lỗi dưới từng ô, dòng báo lỗi ở đầu, xem trước đổi
 * dòng), để nút xác nhận không bị cắt; kéo giãn được. Chỉ nới ra, không vượt quá màn hình. Chép từ nhóm Kho.
 */
public final class FitDialog {

	private FitDialog() {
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
		double extra = pane.prefHeight(pane.getWidth()) - pane.getScene().getHeight();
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
