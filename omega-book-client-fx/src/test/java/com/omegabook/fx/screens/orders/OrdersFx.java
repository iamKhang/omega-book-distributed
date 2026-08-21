package com.omegabook.fx.screens.orders;

import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;

import com.omegabook.fx.testing.Fx;
import com.omegabook.fx.ui.Toasts;
import com.omegabook.fx.view.FilterChip;
import com.omegabook.fx.view.ListDetailView;

import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Labeled;
import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;
import javafx.stage.Stage;
import javafx.stage.Window;

/** Tiện ích chung cho test giao diện Đơn bán, Đổi trả, Hoàn tiền. */
public final class OrdersFx {

	/** Chọn file giả: lưu Excel vào {@code excel}, không mở được PDF (ghi lại file đã tạo). */
	public static final class FakePicker implements OrderFiles.Picker {
		private final Path excel;
		public final List<Path> opened = new CopyOnWriteArrayList<>();

		public FakePicker(Path excel) {
			this.excel = excel;
		}

		@Override
		public Path saveExcel(Node owner, String suggestedName) {
			return excel;
		}

		@Override
		public boolean open(Path file) {
			opened.add(file);
			return false;
		}
	}

	private OrdersFx() {
	}

	public static void waitLoaded(ListDetailView<?, ?> view) {
		Fx.waitUntil("tải danh sách", () -> !view.loadingProperty().get() && !view.table().getItems().isEmpty());
	}

	/** Mở chi tiết dòng {@code index} (như bấm vào dòng). */
	public static void open(ListDetailView<?, ?> view, int index) {
		Fx.run(() -> {
			view.table().getSelectionModel().select(index);
			view.table().requestFocus();
			view.table().fireEvent(new javafx.scene.input.KeyEvent(javafx.scene.input.KeyEvent.KEY_PRESSED, "", "",
					javafx.scene.input.KeyCode.ENTER, false, false, false, false));
		});
	}

	/** Chọn một lựa chọn của chip lọc như người dùng (báo thay đổi để tải lại). */
	public static void choose(FilterChip<?> chip, String label) {
		Fx.run(() -> {
			MenuButton button = (MenuButton) chip.node();
			MenuItem item = button.getItems().stream().filter(i -> label.equals(i.getText())).findFirst()
					.orElseThrow(() -> new AssertionError("Không có lựa chọn " + label));
			item.fire();
		});
	}

	public static void waitToast(String part) {
		Fx.waitUntil("thông báo \"" + part + "\" (đang có " + Fx.call(Toasts::visible) + ")",
				() -> Toasts.visible().stream().anyMatch(t -> t.contains(part)));
	}

	/** Chữ của node có id (Label, Button...). */
	public static String text(String id) {
		return Fx.call(() -> findNode(id).map(n -> n instanceof Labeled l ? l.getText() : n.toString()).orElse(null));
	}

	/** Có chữ chứa {@code part} trong một cửa sổ đang mở. */
	public static boolean hasText(String part) {
		return Fx.call(() -> {
			for (Window window : List.copyOf(Window.getWindows())) {
				if (window.isShowing() && window.getScene() != null && contains(window.getScene().getRoot(), part)) {
					return true;
				}
			}
			return false;
		});
	}

	private static boolean contains(Node node, String part) {
		if (node instanceof Labeled labeled && labeled.getText() != null && labeled.getText().contains(part)) {
			return true;
		}
		if (node instanceof javafx.scene.text.Text text && text.getText() != null && text.getText().contains(part)) {
			return true;
		}
		if (node instanceof javafx.scene.Parent parent) {
			for (Node child : parent.getChildrenUnmodifiable()) {
				if (contains(child, part)) {
					return true;
				}
			}
		}
		return false;
	}

	public static boolean exists(String id) {
		return Fx.call(() -> findNode(id).isPresent());
	}

	/** Tìm node có id trong mọi cửa sổ đang mở (hộp thoại, ngăn kéo). */
	public static Optional<Node> findNode(String id) {
		for (Window window : List.copyOf(Window.getWindows())) {
			if (window.isShowing() && window.getScene() != null) {
				Node node = window.getScene().getRoot().lookup("#" + id);
				if (node != null) {
					return Optional.of(node);
				}
			}
		}
		return Optional.empty();
	}

	/** Chờ nút có chữ {@code text} hiện trong một hộp thoại rồi bấm (không chặn luồng test). */
	public static void fireDialogButton(String text) {
		Fx.waitUntil("nút \"" + text + "\"", () -> dialogButton(text).isPresent());
		Button button = Fx.call(() -> dialogButton(text).get());
		Platform.runLater(button::fire);
	}

	/** Chờ nút có id hiện rồi bấm (không chặn luồng test: nút có thể mở hộp thoại). */
	public static void fire(String id) {
		Fx.waitUntil("nút #" + id, () -> findNode(id).map(n -> n.isVisible() && !n.isDisabled()).orElse(false));
		Button button = (Button) Fx.call(() -> findNode(id).get());
		Platform.runLater(button::fire);
	}

	private static Optional<Button> dialogButton(String text) {
		for (Window window : List.copyOf(Window.getWindows())) {
			if (window instanceof Stage stage && stage.getOwner() != null && stage.isShowing()) {
				for (Node node : stage.getScene().getRoot().lookupAll(".button")) {
					if (node instanceof Button button && text.equals(button.getText())) {
						return Optional.of(button);
					}
				}
			}
		}
		return Optional.empty();
	}

	public static void closeDialogs() {
		Fx.run(() -> Window.getWindows().stream().filter(w -> w instanceof Stage s && s.getOwner() != null)
				.toList().forEach(w -> ((Stage) w).close()));
	}
}
