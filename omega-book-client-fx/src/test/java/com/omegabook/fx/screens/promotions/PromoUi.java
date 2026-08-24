package com.omegabook.fx.screens.promotions;

import java.util.List;
import java.util.Optional;
import java.util.function.Predicate;

import org.testfx.api.FxRobot;

import com.omegabook.fx.testing.Fx;
import com.omegabook.fx.ui.Toasts;
import com.omegabook.fx.view.ChoiceField;
import com.omegabook.fx.view.ListDetailView;

import javafx.application.Platform;
import javafx.event.ActionEvent;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBase;
import javafx.scene.control.Label;
import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;
import javafx.scene.control.TableView;
import javafx.scene.control.TextInputControl;
import javafx.stage.Stage;
import javafx.stage.Window;

/**
 * Thao tác chung của test Khuyến mãi và Voucher (chép từ test Kho). Nút được bấm bằng {@code fire()} gửi vào hàng đợi JavaFX (không chờ), vì
 * nhiều nút mở hộp thoại chặn; sau đó test chờ kết quả bằng {@link Fx#waitUntil}.
 */
public final class PromoUi {

	private final FxRobot robot = new FxRobot();

	public FxRobot robot() {
		return robot;
	}

	/** Đóng mọi cửa sổ có cửa sổ cha (hộp thoại còn mở, thẻ kho) sau mỗi test. */
	public static void closeOwnedWindows() {
		Fx.run(() -> Window.getWindows().stream().filter(w -> w instanceof Stage s && s.getOwner() != null).toList()
				.forEach(w -> ((Stage) w).close()));
	}

	public static void waitLoaded(ListDetailView<?, ?> view) {
		Fx.waitUntil("tải danh sách", () -> !view.loadingProperty().get() && !view.table().getItems().isEmpty());
	}

	/** Chọn dòng có mã {@code id} (cột đầu) và mở chi tiết. */
	public <S> void open(ListDetailView<S, ?> view, Predicate<S> row) {
		Fx.waitUntil("có dòng cần mở", () -> view.table().getItems().stream().anyMatch(row));
		Fx.run(() -> {
			S item = view.table().getItems().stream().filter(row).findFirst().orElseThrow();
			view.table().getSelectionModel().select(item);
			view.table().fireEvent(new javafx.scene.input.KeyEvent(javafx.scene.input.KeyEvent.KEY_PRESSED, "", "",
					javafx.scene.input.KeyCode.ENTER, false, false, false, false));
		});
	}

	/** Chạy trên luồng JavaFX (gọi thẳng nếu đang ở luồng đó, ví dụ trong điều kiện của {@link Fx#waitUntil}). */
	private static <T> T call(java.util.concurrent.Callable<T> work) {
		if (Platform.isFxApplicationThread()) {
			try {
				return work.call();
			} catch (Exception e) {
				throw new IllegalStateException(e);
			}
		}
		return Fx.call(work);
	}

	/** Nút đang hiện trên một cửa sổ đang mở, {@code null} nếu không có. Không chờ. */
	public Node find(String query) {
		return call(() -> robot.lookup(query).queryAll().stream().filter(PromoUi::showing).findFirst().orElse(null));
	}

	private static boolean showing(Node node) {
		if (node.getScene() == null || node.getScene().getWindow() == null || !node.getScene().getWindow().isShowing()) {
			return false;
		}
		for (Node n = node; n != null; n = n.getParent()) {
			if (!n.isVisible()) {
				return false;
			}
		}
		return true;
	}

	public boolean present(String query) {
		return find(query) != null;
	}

	public void waitFor(String query) {
		Fx.waitUntil("hiện " + query, () -> find(query) != null);
	}

	/** Bấm nút (chờ nút hiện và bật). */
	public void click(String query) {
		Fx.waitUntil("nút " + query + " bật", () -> find(query) != null && !find(query).isDisabled());
		ButtonBase button = (ButtonBase) find(query);
		Platform.runLater(button::fire);
	}

	/** Nút có chữ {@code text} của hộp thoại mở sau cùng (hỏi lại, báo lỗi). */
	public void dialogButton(String text) {
		Fx.waitUntil("hộp thoại có nút " + text, () -> dialogButtonNow(text).isPresent());
		Button button = Fx.call(() -> dialogButtonNow(text).orElseThrow());
		Platform.runLater(button::fire);
	}

	private Optional<Button> dialogButtonNow(String text) {
		List<Window> windows = Window.getWindows().stream().filter(Window::isShowing).toList();
		for (int i = windows.size() - 1; i >= 0; i--) {
			Optional<Button> found = robot.from(windows.get(i).getScene().getRoot()).lookup(".dialog-pane .button")
					.match(n -> n instanceof Button b && text.equals(b.getText())).tryQuery();
			if (found.isPresent()) {
				return found;
			}
		}
		return Optional.empty();
	}

	/** Có chữ (một nhãn) trong một hộp thoại đang mở. */
	public boolean dialogText(String fragment) {
		return call(() -> Window.getWindows().stream().filter(Window::isShowing).anyMatch(window -> robot
				.from(window.getScene().getRoot()).lookup(".dialog-pane .label")
				.match(n -> n instanceof Label l && l.getText() != null && l.getText().contains(fragment)).tryQuery()
				.isPresent()));
	}

	public void type(String query, String text) {
		waitFor(query);
		Fx.run(() -> ((TextInputControl) find(query)).setText(text));
	}

	/** Gõ mã vào ô rồi Enter (ô quét mã, ô thêm sản phẩm). */
	public void enter(String query, String text) {
		waitFor(query);
		Fx.run(() -> {
			TextInputControl field = (TextInputControl) find(query);
			field.setText(text);
			field.fireEvent(new ActionEvent());
		});
	}

	/** Chữ của nhãn/ô đang hiện, {@code null} nếu chưa có. Không chờ (dùng được trong {@link Fx#waitUntil}). */
	public String text(String query) {
		return call(() -> {
			Node node = find(query);
			if (node == null) {
				return null;
			}
			return node instanceof Label label ? label.getText() : ((TextInputControl) node).getText();
		});
	}

	@SuppressWarnings("unchecked")
	public <V> void choose(String query, V value) {
		waitFor(query);
		Fx.run(() -> ((ChoiceField<V>) find(query)).select(value));
	}

	/** Chọn một mục của chip lọc (MenuButton). */
	public void chip(String id, String label) {
		waitFor("#" + id);
		Fx.run(() -> {
			MenuButton chip = (MenuButton) find("#" + id);
			MenuItem item = chip.getItems().stream().filter(i -> label.equals(i.getText())).findFirst().orElseThrow();
			item.fire();
		});
	}

	@SuppressWarnings("unchecked")
	public <S> TableView<S> table(String query) {
		waitFor(query);
		return call(() -> (TableView<S>) find(query));
	}

	public static void waitToast(String fragment) {
		Fx.waitUntil("thông báo \"" + fragment + "\"", () -> Toasts.visible().stream().anyMatch(t -> t.contains(fragment)));
	}

	/** Có chữ ở bất kì đâu trong cây {@code root}. */
	public static boolean hasText(Parent root, String fragment) {
		return java.util.stream.Stream.concat(root.lookupAll(".label").stream(), root.lookupAll(".table-cell").stream())
				.anyMatch(n -> n instanceof javafx.scene.control.Labeled l && l.getText() != null
						&& l.getText().contains(fragment));
	}

	/** Lời nhắn lỗi đang hiện dưới ô {@code query} của một {@code Form}, rỗng nếu không có. Không chờ. */
	public String fieldError(String query) {
		return call(() -> {
			Node control = find(query);
			if (control == null || !(control.getParent() instanceof Parent box)) {
				return "";
			}
			return box.getChildrenUnmodifiable().stream()
					.filter(n -> n instanceof Label l && l.getStyleClass().contains("ob-field-error") && l.isVisible())
					.map(n -> ((Label) n).getText()).findFirst().orElse("");
		});
	}

	public void waitFieldError(String query, String message) {
		try {
			Fx.waitUntil("lỗi \"" + message + "\" dưới " + query, () -> message.equals(fieldError(query)));
		} catch (AssertionError e) {
			throw new AssertionError(e.getMessage() + " (đang hiện: \"" + fieldError(query) + "\")", e);
		}
	}

	/** Gõ vào ô chữ nhiều dòng của hộp thoại mở sau cùng (hỏi lí do). */
	public void dialogTextArea(String text) {
		Fx.waitUntil("hộp thoại có ô lí do", () -> dialogArea() != null);
		Fx.run(() -> dialogArea().setText(text));
	}

	private javafx.scene.control.TextArea dialogArea() {
		List<Window> windows = call(() -> Window.getWindows().stream().filter(Window::isShowing).toList());
		for (int i = windows.size() - 1; i >= 0; i--) {
			Window window = windows.get(i);
			Optional<Node> found = call(() -> robot.from(window.getScene().getRoot()).lookup(".dialog-pane .text-area")
					.tryQuery());
			if (found.isPresent()) {
				return (javafx.scene.control.TextArea) found.get();
			}
		}
		return null;
	}

	/** Đang có hộp thoại (cửa sổ có cửa sổ cha) mở. */
	public static boolean dialogOpen() {
		return Fx.call(() -> Window.getWindows().stream()
				.anyMatch(w -> w.isShowing() && w instanceof Stage s && s.getOwner() != null));
	}
}
