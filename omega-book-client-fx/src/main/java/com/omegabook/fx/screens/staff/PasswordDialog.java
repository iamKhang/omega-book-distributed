package com.omegabook.fx.screens.staff;

import com.omegabook.fx.ui.Dialogs;
import com.omegabook.fx.ui.Icons;
import com.omegabook.fx.ui.Toasts;
import com.omegabook.fx.ui.Tone;
import com.omegabook.fx.ui.Ui;

import atlantafx.base.theme.Styles;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

/**
 * Hiện mật khẩu tạm đúng một lần (sau khi thêm nhân viên hoặc đặt lại mật khẩu): ô chỉ đọc chọn được, nút sao chép.
 * Mật khẩu không ghi vào log, không giữ lại sau khi đóng hộp thoại.
 */
final class PasswordDialog {

	private PasswordDialog() {
	}

	/** Hộp thoại chặn tới khi người dùng bấm "Đã giao mật khẩu". */
	static void show(Node owner, String employeeId, String name, String password, String message) {
		Dialog<ButtonType> dialog = new Dialog<>();
		dialog.setTitle("Mật khẩu tạm");
		dialog.setHeaderText("Mật khẩu tạm của " + name);
		ButtonType done = new ButtonType("Đã giao mật khẩu", ButtonBar.ButtonData.OK_DONE);
		dialog.getDialogPane().getButtonTypes().add(done);
		dialog.getDialogPane().setId("password-dialog");

		TextField secret = new TextField(password);
		secret.setId("temp-password");
		secret.setEditable(false);
		secret.getStyleClass().add("ob-secret");
		HBox.setHgrow(secret, Priority.ALWAYS);
		Button copy = Ui.button("Sao chép", Icons.EXPORT);
		copy.setId("copy-password");
		copy.getStyleClass().add(Styles.FLAT);
		copy.setOnAction(e -> {
			ClipboardContent content = new ClipboardContent();
			content.putString(secret.getText());
			Clipboard.getSystemClipboard().setContent(content);
			Toasts.success("Đã chép mật khẩu tạm");
		});
		HBox box = new HBox(secret, copy);
		box.getStyleClass().add("ob-secret-box");

		Label lead = new Label(message);
		lead.setWrapText(true);
		lead.setId("password-message");
		VBox content = new VBox(Ui.SPACE_3, lead, box,
				StaffParts.callout(Icons.WARNING, "Mật khẩu chỉ hiện một lần cho " + name + " (" + employeeId
						+ "). Hãy giao cho nhân viên và nhắc đổi mật khẩu sau khi đăng nhập.", Tone.WARNING));
		content.setPrefWidth(480);
		dialog.getDialogPane().setContent(StaffStyles.apply(content));
		dialog.setOnShown(e -> {
			secret.requestFocus();
			secret.selectAll();
		});
		Dialogs.prepare(dialog, owner).showAndWait();
		secret.clear();
	}
}
