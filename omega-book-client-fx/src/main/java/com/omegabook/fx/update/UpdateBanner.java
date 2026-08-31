package com.omegabook.fx.update;

import com.omegabook.fx.app.ClientBuild;
import com.omegabook.fx.shell.Shell;
import com.omegabook.fx.ui.Icons;
import com.omegabook.fx.ui.Ui;

import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.util.Duration;

/**
 * Dải báo "Có phiên bản mới" dưới thanh trên của cửa sổ chính. Không chặn công việc: bấm "Khởi động lại để cập nhật" chỉ
 * được khi không có gì dở dang ({@link Shell#updateBlocker()}: đang thanh toán, giỏ hàng chưa lưu tạm, ...). Máy không
 * chạy qua trình cập nhật thì chỉ hướng dẫn cập nhật bằng tay.
 */
public final class UpdateBanner extends HBox {

	private final Label message = new Label();
	private final Label reason = Ui.label("", "ob-update-reason");
	private final Button restart = Ui.primary("Khởi động lại để cập nhật", Icons.UPDATE);
	private final Button later = Ui.button("Để sau", null);
	private final Timeline poll = new Timeline(new KeyFrame(Duration.seconds(1), e -> refreshButton()));
	private final boolean launcher;
	private UpdateStatus status = UpdateStatus.NONE;
	private String dismissed;
	private Runnable onRestart = () -> {
	};

	public UpdateBanner() {
		this(ClientBuild.underLauncher());
	}

	/** @param launcher có trình cập nhật đứng sau (khởi động lại là cập nhật được) */
	public UpdateBanner(boolean launcher) {
		this.launcher = launcher;
		setId("update-banner");
		getStyleClass().add("ob-update-banner");
		message.setId("update-message");
		message.getStyleClass().add("ob-update-message");
		message.setWrapText(true);
		reason.setId("update-reason");
		reason.setWrapText(true);
		restart.setId("update-restart");
		later.setId("update-later");
		restart.setOnAction(e -> {
			if (Shell.updateBlocker() == null) {
				onRestart.run();
			} else {
				refreshButton();
			}
		});
		later.setOnAction(e -> {
			dismissed = status.latest();
			hideBanner();
		});
		VBox texts = new VBox(2, message, reason);
		HBox.setHgrow(texts, Priority.ALWAYS);
		getChildren().addAll(Icons.of(Icons.UPDATE, 20), texts, restart, later);
		poll.setCycleCount(Timeline.INDEFINITE);
		hideBanner();
	}

	public void setOnRestart(Runnable action) {
		this.onRestart = action == null ? () -> {
		} : action;
	}

	public UpdateStatus status() {
		return status;
	}

	/** Cập nhật theo kết quả hỏi máy chủ. Bản đã bấm "Để sau" không hiện lại tới khi có bản mới hơn nữa. */
	public void show(UpdateStatus next) {
		status = next == null ? UpdateStatus.NONE : next;
		if (!status.available() || (status.kind() == UpdateStatus.Kind.AVAILABLE && status.latest().equals(dismissed))) {
			hideBanner();
			return;
		}
		boolean required = status.kind() == UpdateStatus.Kind.REQUIRED;
		String text = "Có phiên bản mới " + status.latest() + " (máy này: " + status.current() + ")";
		if (launcher) {
			text += required ? " — bắt buộc cập nhật: lần đăng nhập sau máy này sẽ phải cập nhật trước."
					: " — khởi động lại để cập nhật.";
		} else {
			text += ". Máy này không chạy qua trình cập nhật Omega Book: cài bản mới bằng bộ cài đặt (hỏi quản trị),"
					+ " hoặc mở ứng dụng bằng biểu tượng Omega Book để tự cập nhật.";
		}
		message.setText(text);
		message.setTooltip(status.notes() == null || status.notes().isBlank() ? null
				: new Tooltip("Có gì mới:\n" + status.notes()));
		Ui.show(launcher, restart);
		Ui.show(!required, later);
		Ui.show(true, this);
		refreshButton();
		if (launcher) {
			poll.play();
		}
	}

	/** Bật nút khi không còn gì dở dang; hiện lí do khi chưa được. */
	public void refreshButton() {
		String blocker = launcher && status.available() ? Shell.updateBlocker() : null;
		restart.setDisable(blocker != null);
		reason.setText(blocker == null ? "" : "Chưa khởi động lại được: " + blocker + ".");
		Ui.show(blocker != null, reason);
	}

	private void hideBanner() {
		poll.stop();
		Ui.show(false, this);
	}

	/** Dừng hẹn giờ (khi bỏ cửa sổ chính). */
	public void dispose() {
		poll.stop();
	}

	// ---------------------------------------------------------------- cho test

	public Button restartButton() {
		return restart;
	}

	public Label messageLabel() {
		return message;
	}

	public Label reasonLabel() {
		return reason;
	}
}
