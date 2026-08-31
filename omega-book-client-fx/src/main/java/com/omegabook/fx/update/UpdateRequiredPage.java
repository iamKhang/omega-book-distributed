package com.omegabook.fx.update;

import com.omegabook.client.api.ApiException;
import com.omegabook.fx.app.ClientBuild;
import com.omegabook.fx.ui.Icons;
import com.omegabook.fx.ui.Ui;

import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

/**
 * Trang thay cho đăng nhập khi máy chủ từ chối vì máy quầy cũ hơn phiên bản tối thiểu ({@code CLIENT_UPDATE_REQUIRED}).
 * Có trình cập nhật thì "Cập nhật ngay" khởi động lại để cập nhật; không có thì hướng dẫn cài bản mới.
 */
public final class UpdateRequiredPage extends StackPane {

	private final Button update = Ui.primary("Cập nhật ngay", Icons.UPDATE);
	private final Button back = Ui.button("Quay lại đăng nhập", Icons.BACK);
	private final Label detail = new Label();

	public UpdateRequiredPage(ApiException error, boolean launcher, Runnable onUpdate, Runnable onBack) {
		setId("update-required");
		getStyleClass().add("ob-update-required");
		String required = error == null || error.error() == null || error.error().errors() == null ? null
				: error.error().errors().get("requiredVersion");
		String latest = error == null || error.error() == null || error.error().errors() == null ? null
				: error.error().errors().get("latestVersion");

		Label title = Ui.label("Máy quầy cần cập nhật", "ob-update-required-title");
		Label message = new Label(error == null ? "Máy chủ yêu cầu cập nhật máy quầy trước khi đăng nhập."
				: error.getMessage());
		message.setWrapText(true);
		message.setId("update-required-message");
		StringBuilder versions = new StringBuilder("Máy này: " + ClientBuild.version());
		if (required != null) {
			versions.append(" · cần tối thiểu: ").append(required);
		}
		if (latest != null) {
			versions.append(" · mới nhất: ").append(latest);
		}
		Label versionLine = Ui.label(versions.toString(), "ob-field-hint");
		versionLine.setId("update-required-versions");

		detail.setWrapText(true);
		detail.setId("update-required-detail");
		detail.getStyleClass().add("ob-field-hint");
		if (launcher) {
			detail.setText("Bấm \"Cập nhật ngay\": ứng dụng tự đóng, tải bản mới từ máy chủ, kiểm tra chữ ký rồi mở lại."
					+ " Dữ liệu bán hàng nằm trên máy chủ nên không mất gì.");
		} else {
			detail.setText("Máy này không chạy qua trình cập nhật Omega Book nên không tự cập nhật được. Hãy cài bản mới"
					+ " bằng bộ cài đặt (hỏi quản trị hệ thống), rồi mở ứng dụng bằng biểu tượng Omega Book.");
		}
		update.setId("update-now");
		update.setDisable(!launcher);
		update.setOnAction(e -> onUpdate.run());
		back.setId("update-back");
		back.setOnAction(e -> onBack.run());

		VBox card = new VBox(Ui.SPACE_3, Icons.of(Icons.UPDATE, 40), title, message, versionLine, detail,
				Ui.row(Ui.SPACE_2, update, back));
		card.getStyleClass().add("ob-update-required-card");
		card.setMaxWidth(560);
		card.setMaxHeight(USE_PREF_SIZE);
		card.setAlignment(Pos.CENTER_LEFT);
		getChildren().add(card);
	}

	public Button updateButton() {
		return update;
	}

	public Button backButton() {
		return back;
	}
}
