package com.omegabook.fx.view;

import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.function.Supplier;

import com.omegabook.fx.concurrent.Tasks;
import com.omegabook.fx.ui.Dialogs;
import com.omegabook.fx.ui.Errors;
import com.omegabook.fx.ui.Ui;

import atlantafx.base.theme.Styles;
import javafx.event.ActionEvent;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.layout.VBox;

/**
 * Hộp thoại nhập liệu gửi lên server ngay khi bấm nút xác nhận (thay {@code FormDialog} của Swing). Dữ liệu sai hoặc
 * server báo lỗi thì hộp thoại vẫn mở, giữ nguyên những gì đã nhập và hiện lỗi ở đầu hộp thoại; thành công mới đóng
 * và trả về kết quả. Trong lúc chờ server, nút bị khoá và không đóng được hộp thoại.
 */
public final class FormDialog<T> {

	private final Dialog<T> dialog = new Dialog<>();
	private final Label banner = Ui.label("", "ob-form-banner");
	private final ProgressIndicator progress = new ProgressIndicator();
	private final Button ok;
	private final Button cancel;
	private boolean busy;
	private T result;

	private FormDialog(Node owner, String title, Node content, String okText, Supplier<Callable<T>> submit) {
		dialog.setTitle(title);
		dialog.setHeaderText(title);
		ButtonType okType = new ButtonType(okText, ButtonBar.ButtonData.OK_DONE);
		ButtonType cancelType = new ButtonType("Đóng", ButtonBar.ButtonData.CANCEL_CLOSE);
		dialog.getDialogPane().getButtonTypes().addAll(cancelType, okType);
		ok = (Button) dialog.getDialogPane().lookupButton(okType);
		cancel = (Button) dialog.getDialogPane().lookupButton(cancelType);
		ok.getStyleClass().add(Styles.ACCENT);
		ok.setId("form-ok");
		banner.setId("form-error");
		banner.setMaxWidth(Double.MAX_VALUE);
		Ui.show(false, banner);
		progress.setPrefSize(18, 18);
		progress.setVisible(false);
		ok.setGraphic(progress);
		VBox box = new VBox(Ui.SPACE_3, banner, content);
		box.setMinWidth(420);
		dialog.getDialogPane().setContent(box);

		ok.addEventFilter(ActionEvent.ACTION, e -> {
			e.consume();
			if (busy) {
				return;
			}
			Callable<T> work = submit.get();
			if (work == null) {
				return;
			}
			setBusy(true);
			Tasks.call(work).disable(ok, cancel).onSuccess(value -> {
				setBusy(false);
				result = value;
				dialog.setResult(value);
				dialog.close();
			}).onError(error -> {
				setBusy(false);
				showError(error);
			}).start();
		});
		cancel.addEventFilter(ActionEvent.ACTION, e -> {
			if (busy) {
				e.consume();
			}
		});
		dialog.setResultConverter(button -> button == okType ? result : null);
		dialog.setOnCloseRequest(e -> {
			if (busy) {
				e.consume();
			}
		});
		Dialogs.prepare(dialog, owner);
	}

	private void setBusy(boolean value) {
		busy = value;
		progress.setVisible(value);
	}

	private void showError(Throwable error) {
		Errors.Problem problem = Errors.describe(error);
		banner.setText(problem.detail() == null ? problem.message() : problem.message() + "\n" + problem.detail());
		Ui.show(true, banner);
	}

	/** Báo lỗi nhập liệu chung ở đầu hộp thoại (lỗi của từng ô: {@link Form}). */
	public void error(String message) {
		banner.setText(message);
		Ui.show(true, banner);
	}

	/**
	 * Mở hộp thoại (chặn tới khi đóng).
	 *
	 * @param submit đọc và kiểm tra form trên luồng JavaFX, trả về việc gọi server (chạy nền) hoặc {@code null} nếu dữ
	 *               liệu chưa hợp lệ (đã tự báo cho người dùng)
	 * @return kết quả từ server, rỗng nếu người dùng đóng
	 */
	public static <T> Optional<T> show(Node owner, String title, Node content, String okText,
			Supplier<Callable<T>> submit) {
		return create(owner, title, content, okText, submit).dialog.showAndWait();
	}

	/** Tạo mà chưa mở (để lớp con hoặc test truy cập {@link #dialog()}). */
	public static <T> FormDialog<T> create(Node owner, String title, Node content, String okText,
			Supplier<Callable<T>> submit) {
		return new FormDialog<>(owner, title, content, okText, submit);
	}

	public Dialog<T> dialog() {
		return dialog;
	}
}
