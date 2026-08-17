package com.omegabook.fx.ui;

import java.util.Optional;

import org.kordamp.ikonli.Ikon;
import org.kordamp.ikonli.javafx.FontIcon;

import com.omegabook.client.api.ApiException;
import com.omegabook.fx.theme.Theme;

import atlantafx.base.theme.Styles;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.TextArea;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.stage.Modality;
import javafx.stage.Window;

/**
 * Hộp thoại xác nhận, báo lỗi, hỏi lí do. Hộp thoại xác nhận nói rõ hậu quả và nút xác nhận ghi đúng việc sẽ làm
 * ("Huỷ đơn", không phải "OK"). Lỗi từ server hiện thông báo tiếng Việt và mã lỗi. Chỉ dùng trên luồng JavaFX; chặn tới
 * khi đóng.
 */
public final class Dialogs {

	private Dialogs() {
	}

	/** Hỏi xác nhận. {@code consequence} là hậu quả (ví dụ "Không hoàn tác được"), có thể {@code null}. */
	public static boolean confirm(Node owner, String title, String message, String consequence, String confirmText) {
		return confirm(owner, title, message, consequence, confirmText, false);
	}

	/** Như {@link #confirm} cho thao tác phá huỷ (xoá, huỷ chứng từ): nút xác nhận màu đỏ, nút mặc định là "Quay lại". */
	public static boolean confirmDanger(Node owner, String title, String message, String consequence,
			String confirmText) {
		return confirm(owner, title, message, consequence, confirmText, true);
	}

	private static boolean confirm(Node owner, String title, String message, String consequence, String confirmText,
			boolean danger) {
		Dialog<ButtonType> dialog = new Dialog<>();
		dialog.setTitle(title);
		dialog.setHeaderText(title);
		ButtonType yes = new ButtonType(confirmText, ButtonBar.ButtonData.OK_DONE);
		ButtonType no = new ButtonType("Quay lại", ButtonBar.ButtonData.CANCEL_CLOSE);
		dialog.getDialogPane().getButtonTypes().addAll(no, yes);
		dialog.getDialogPane().setContent(body(danger ? Icons.WARNING : Icons.HELP, danger ? Tone.DANGER : Tone.INFO,
				message, consequence));
		Button yesButton = (Button) dialog.getDialogPane().lookupButton(yes);
		Button noButton = (Button) dialog.getDialogPane().lookupButton(no);
		yesButton.getStyleClass().add(danger ? "danger" : Styles.ACCENT);
		yesButton.setDefaultButton(!danger);
		noButton.setDefaultButton(danger);
		return prepare(dialog, owner).showAndWait().filter(yes::equals).isPresent();
	}

	/** Báo lỗi ({@code title} {@code null}: lấy theo loại lỗi). Hết phiên đăng nhập thì bỏ qua (ứng dụng tự xử lí). */
	public static void error(Node owner, String title, Throwable error) {
		if (error instanceof ApiException api && api.isSessionExpired()) {
			return;
		}
		Errors.Problem problem = Errors.describe(error);
		message(owner, title == null ? problem.title() : title, problem.message(), problem.detail(), Icons.ERROR,
				Tone.DANGER);
	}

	public static void info(Node owner, String title, String message) {
		message(owner, title, message, null, Icons.INFO, Tone.INFO);
	}

	public static void warning(Node owner, String title, String message) {
		message(owner, title, message, null, Icons.WARNING, Tone.WARNING);
	}

	private static void message(Node owner, String title, String message, String detail, Ikon icon, Tone tone) {
		Dialog<ButtonType> dialog = new Dialog<>();
		dialog.setTitle(title);
		dialog.setHeaderText(title);
		dialog.getDialogPane().getButtonTypes().add(new ButtonType("Đóng", ButtonBar.ButtonData.OK_DONE));
		dialog.getDialogPane().setContent(body(icon, tone, message, detail));
		prepare(dialog, owner).showAndWait();
	}

	/** Hỏi lí do (bắt buộc nhập); rỗng nếu người dùng bỏ qua. */
	public static Optional<String> askReason(Node owner, String title, String message) {
		Dialog<String> dialog = new Dialog<>();
		dialog.setTitle(title);
		dialog.setHeaderText(title);
		ButtonType ok = new ButtonType("Xác nhận", ButtonBar.ButtonData.OK_DONE);
		dialog.getDialogPane().getButtonTypes().addAll(new ButtonType("Quay lại", ButtonBar.ButtonData.CANCEL_CLOSE),
				ok);
		TextArea reason = new TextArea();
		reason.setPromptText("Lí do");
		reason.setPrefRowCount(3);
		reason.setWrapText(true);
		Label error = Ui.label("", "ob-field-error");
		Ui.show(false, error);
		VBox content = new VBox(Ui.SPACE_2, Ui.label(message), reason, error);
		content.setPrefWidth(420);
		dialog.getDialogPane().setContent(content);
		Button okButton = (Button) dialog.getDialogPane().lookupButton(ok);
		okButton.getStyleClass().add(Styles.ACCENT);
		okButton.addEventFilter(javafx.event.ActionEvent.ACTION, e -> {
			if (reason.getText().isBlank()) {
				error.setText("Vui lòng nhập lí do");
				Ui.show(true, error);
				reason.requestFocus();
				e.consume();
			}
		});
		dialog.setResultConverter(button -> button == ok ? reason.getText().trim() : null);
		Platform.runLater(reason::requestFocus);
		return prepare(dialog, owner).showAndWait();
	}

	private static Node body(Ikon icon, Tone tone, String message, String detail) {
		FontIcon graphic = Icons.of(icon);
		graphic.getStyleClass().addAll("ob-dialog-icon", tone.styleClass());
		Label text = new Label(message);
		text.setWrapText(true);
		text.getStyleClass().add("text-base");
		VBox texts = new VBox(Ui.SPACE_2, text);
		if (detail != null && !detail.isBlank()) {
			Label small = Ui.label(detail, "ob-dialog-detail");
			small.setWrapText(true);
			texts.getChildren().add(small);
		}
		HBox box = new HBox(Ui.SPACE_4, graphic, texts);
		box.setPrefWidth(440);
		box.setMaxWidth(520);
		return box;
	}

	/** Gắn hộp thoại vào cửa sổ của {@code owner}, đặt theme. Dùng cho mọi {@link Dialog} tự dựng. */
	public static <R> Dialog<R> prepare(Dialog<R> dialog, Node owner) {
		Window window = Ui.window(owner);
		if (window != null) {
			dialog.initOwner(window);
		}
		dialog.initModality(Modality.WINDOW_MODAL);
		dialog.setGraphic(null);
		if (dialog.getDialogPane().getScene() != null) {
			Theme.apply(dialog.getDialogPane().getScene());
		}
		return dialog;
	}
}
