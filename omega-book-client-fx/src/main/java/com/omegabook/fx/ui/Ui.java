package com.omegabook.fx.ui;

import java.util.List;

import org.kordamp.ikonli.Ikon;

import com.omegabook.client.session.ClientContext;
import com.omegabook.common.enums.Permission;

import atlantafx.base.theme.Styles;
import javafx.application.Platform;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Control;
import javafx.scene.control.Label;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.Window;

/** Các mảnh giao diện nhỏ dùng chung và hằng số khoảng cách (lưới 4 px). */
public final class Ui {

	public static final double SPACE_1 = 4;
	public static final double SPACE_2 = 8;
	public static final double SPACE_3 = 12;
	public static final double SPACE_4 = 16;
	public static final double SPACE_6 = 24;
	public static final double SPACE_8 = 32;

	private Ui() {
	}

	public static Label label(String text, String... styleClasses) {
		Label label = new Label(text);
		label.getStyleClass().addAll(styleClasses);
		return label;
	}

	/** Khoảng trống giãn ra trong HBox (đẩy phần sau sang phải). */
	public static Region spacer() {
		Region region = new Region();
		HBox.setHgrow(region, Priority.ALWAYS);
		VBox.setVgrow(region, Priority.ALWAYS);
		return region;
	}

	public static HBox row(double spacing, Node... nodes) {
		HBox box = new HBox(spacing, nodes);
		box.setAlignment(Pos.CENTER_LEFT);
		return box;
	}

	public static VBox column(double spacing, Node... nodes) {
		return new VBox(spacing, nodes);
	}

	public static Button button(String text, Ikon icon) {
		Button button = new Button(text);
		if (icon != null) {
			button.setGraphic(Icons.of(icon, 16));
		}
		return button;
	}

	/** Nút chính (nền màu nhấn). Mỗi vùng chỉ nên có một nút chính. */
	public static Button primary(String text, Ikon icon) {
		Button button = button(text, icon);
		button.getStyleClass().add(Styles.ACCENT);
		button.setDefaultButton(false);
		return button;
	}

	/** Nút cho thao tác có hậu quả khó đảo ngược (huỷ, xoá). */
	public static Button danger(String text, Ikon icon) {
		Button button = button(text, icon);
		button.getStyleClass().add("danger");
		return button;
	}

	/** Nút chỉ có icon, bắt buộc có chú thích (đọc được khi di chuột). */
	public static Button iconButton(Ikon icon, String tooltip) {
		Button button = new Button(null, Icons.of(icon, 18));
		button.getStyleClass().add("ob-icon-button");
		button.setTooltip(new Tooltip(tooltip));
		button.setAccessibleText(tooltip);
		return button;
	}

	/**
	 * Khoá các control khi nhân viên không có quyền (ở cửa hàng gốc hoặc toàn chuỗi) và ghi lí do vào chú thích. Chỉ
	 * để dễ dùng: server luôn kiểm tra lại.
	 *
	 * @return có quyền hay không
	 */
	public static boolean lockWithout(Permission permission, Node... controls) {
		boolean allowed = ClientContext.can(permission);
		if (!allowed) {
			for (Node control : controls) {
				if (!control.disableProperty().isBound()) {
					control.setDisable(true);
				}
				if (control instanceof Control c) {
					c.setTooltip(new Tooltip("Bạn không có quyền \"" + permission.displayName() + "\""));
				}
			}
		}
		return allowed;
	}

	/** Ẩn hẳn (không chiếm chỗ) hoặc hiện các node. */
	public static void show(boolean visible, Node... nodes) {
		for (Node node : nodes) {
			node.setVisible(visible);
			node.setManaged(visible);
		}
	}

	public static void show(boolean visible, List<? extends Node> nodes) {
		show(visible, nodes.toArray(Node[]::new));
	}

	/** Chạy trên luồng JavaFX (ngay nếu đang ở đó). */
	public static void fx(Runnable action) {
		if (Platform.isFxApplicationThread()) {
			action.run();
		} else {
			Platform.runLater(action);
		}
	}

	/** Bắt buộc đang ở luồng JavaFX (lỗi lập trình nếu không). */
	public static void requireFxThread() {
		if (!Platform.isFxApplicationThread()) {
			throw new IllegalStateException("Chỉ gọi trên luồng JavaFX, đang ở " + Thread.currentThread().getName());
		}
	}

	/** Cửa sổ chứa node, {@code null} nếu node chưa hiển thị. */
	public static Window window(Node node) {
		return node == null || node.getScene() == null ? null : node.getScene().getWindow();
	}

	/**
	 * Mã dùng làm id của node từ một chữ tiếng Việt: bỏ dấu, chữ thường, khoảng trắng thành gạch ngang, ví dụ "Thêm
	 * sách" thành "them-sach" (để tra bằng {@code #action-them-sach}).
	 */
	public static String slug(String text) {
		if (text == null) {
			return "";
		}
		String plain = java.text.Normalizer.normalize(text, java.text.Normalizer.Form.NFD).replaceAll("\\p{M}+", "")
				.replace('đ', 'd').replace('Đ', 'D').toLowerCase(java.util.Locale.ROOT);
		return plain.replaceAll("[^a-z0-9]+", "-").replaceAll("^-|-$", "");
	}

	/** Chữ cái đầu của tên (ảnh đại diện), ví dụ "Nguyễn Văn An" thành "NA". */
	public static String initials(String name) {
		if (name == null || name.isBlank()) {
			return "?";
		}
		String[] parts = name.trim().split("\\s+");
		String first = parts[0].substring(0, 1);
		String last = parts.length > 1 ? parts[parts.length - 1].substring(0, 1) : "";
		return (first + last).toUpperCase(java.util.Locale.forLanguageTag("vi"));
	}
}
