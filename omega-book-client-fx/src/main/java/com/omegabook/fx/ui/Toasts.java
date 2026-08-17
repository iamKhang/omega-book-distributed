package com.omegabook.fx.ui;

import java.util.List;
import java.util.logging.Logger;

import org.kordamp.ikonli.Ikon;
import org.kordamp.ikonli.javafx.FontIcon;

import com.omegabook.client.api.ApiException;

import javafx.animation.PauseTransition;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.util.Duration;

/**
 * Thông báo ngắn ở góc trên phải cửa sổ chính, tự ẩn sau vài giây (lỗi giữ lâu hơn), bấm X để đóng ngay. Gọi được từ
 * mọi luồng (tự chuyển sang luồng JavaFX).
 */
public final class Toasts {

	private static final Logger LOGGER = Logger.getLogger(Toasts.class.getName());
	private static final int MAX_VISIBLE = 4;

	private Toasts() {
	}

	public static void success(String message) {
		show(Tone.SUCCESS, message, null);
	}

	public static void info(String message) {
		show(Tone.INFO, message, null);
	}

	public static void warning(String message) {
		show(Tone.WARNING, message, null);
	}

	public static void error(String message) {
		show(Tone.DANGER, message, null);
	}

	/**
	 * Báo lỗi của một thao tác ({@code prefix} ví dụ "Không thể tải danh sách: "). Lỗi hết phiên đăng nhập được bỏ qua
	 * vì ứng dụng đã tự về màn hình đăng nhập và báo riêng.
	 */
	public static void error(String prefix, Throwable error) {
		if (error instanceof ApiException api && api.isSessionExpired()) {
			return;
		}
		Errors.Problem problem = Errors.describe(error);
		show(Tone.DANGER, (prefix == null ? "" : prefix) + problem.message(), problem.detail());
	}

	/** Lời nhắn cho người dùng của một lỗi (thông báo tiếng Việt của server nếu có). */
	public static String message(Throwable error) {
		return Errors.describe(error).message();
	}

	public static void show(Tone tone, String title, String text) {
		Ui.fx(() -> showNow(tone, title, text));
	}

	private static void showNow(Tone tone, String title, String text) {
		VBox layer = Overlays.toastLayer();
		if (layer == null) {
			LOGGER.info(() -> "Toast (chưa có cửa sổ chính): " + title);
			return;
		}
		FontIcon icon = Icons.of(icon(tone));
		icon.getStyleClass().add("ob-toast-icon");
		Label titleLabel = Ui.label(title, "ob-toast-title");
		titleLabel.setWrapText(true);
		VBox texts = new VBox(2, titleLabel);
		if (text != null && !text.isBlank()) {
			Label body = Ui.label(text, "ob-toast-text");
			body.setWrapText(true);
			texts.getChildren().add(body);
		}
		Button close = Ui.iconButton(Icons.CLOSE, "Đóng");
		HBox toast = new HBox(Ui.SPACE_3, icon, texts, Ui.spacer(), close);
		toast.getStyleClass().addAll("ob-toast", "elevation-2", tone.styleClass());
		toast.setMaxWidth(420);
		toast.setUserData(title);
		close.setOnAction(e -> dismiss(toast));
		layer.getChildren().add(toast);
		while (layer.getChildren().size() > MAX_VISIBLE) {
			layer.getChildren().remove(0);
		}
		Motion.enter(toast, -8);
		PauseTransition wait = new PauseTransition(Duration.seconds(tone == Tone.DANGER ? 7 : 4));
		wait.setOnFinished(e -> dismiss(toast));
		wait.play();
	}

	private static void dismiss(Node toast) {
		if (toast.getParent() == null) {
			return;
		}
		Motion.exit(toast, () -> {
			if (toast.getParent() instanceof VBox parent) {
				parent.getChildren().remove(toast);
			}
		});
	}

	/** Tiêu đề các toast đang hiện (cho test). */
	public static List<String> visible() {
		VBox layer = Overlays.toastLayer();
		return layer == null ? List.of()
				: layer.getChildren().stream().map(node -> String.valueOf(node.getUserData())).toList();
	}

	private static Ikon icon(Tone tone) {
		return switch (tone) {
		case SUCCESS -> Icons.SUCCESS;
		case WARNING -> Icons.WARNING;
		case DANGER -> Icons.ERROR;
		default -> Icons.INFO;
		};
	}
}
