package com.omegabook.fx.screens.catalog;

import org.kordamp.ikonli.Ikon;

import com.omegabook.fx.ui.Icons;
import com.omegabook.fx.ui.StatusBadge;
import com.omegabook.fx.ui.Tone;
import com.omegabook.fx.ui.Ui;

import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

/** Mảnh giao diện nhỏ dùng chung trong phần chi tiết và biểu mẫu của nhóm Danh mục. */
public final class Parts {

	private Parts() {
	}

	/** Tiêu đề nhỏ viết hoa của một phần trong ngăn kéo chi tiết. */
	public static Label sectionTitle(String text) {
		return Ui.label(text.toUpperCase(java.util.Locale.forLanguageTag("vi")), "ob-section-title");
	}

	/** Một phần: tiêu đề và nội dung. */
	public static VBox section(String title, Node... content) {
		VBox box = new VBox(sectionTitle(title));
		box.getChildren().addAll(content);
		box.getStyleClass().add("ob-section");
		return box;
	}

	/** Tiêu đề một phần của biểu mẫu, kèm dòng giải thích (có thể {@code null}). */
	public static VBox formSection(String title, String text) {
		VBox box = new VBox(2, Ui.label(title, "ob-form-section-title"));
		if (text != null) {
			Label note = Ui.label(text, "ob-form-section-text");
			note.setWrapText(true);
			box.getChildren().add(note);
		}
		return box;
	}

	public static HBox badges(Node... badges) {
		HBox row = new HBox();
		row.getStyleClass().add("ob-badge-row");
		row.getChildren().addAll(badges);
		return row;
	}

	public static StatusBadge badge(String text, Tone tone) {
		return new StatusBadge(text, tone);
	}

	/** Ô số liệu nhỏ (giá trị đậm, nhãn phụ) trong phần chi tiết. */
	public static VBox stat(String value, String label) {
		VBox box = new VBox(Ui.label(value, "ob-stat-value"), Ui.label(label, "ob-stat-label"));
		box.getStyleClass().add("ob-stat");
		HBox.setHgrow(box, Priority.ALWAYS);
		box.setMaxWidth(Double.MAX_VALUE);
		return box;
	}

	public static HBox stats(Node... stats) {
		HBox row = new HBox(stats);
		row.getStyleClass().add("ob-stat-row");
		return row;
	}

	/** Chữ cái đầu trong vòng tròn lớn (khách hàng, nhà cung cấp, thương hiệu). */
	public static Label avatar(String name) {
		Label label = Ui.label(Ui.initials(name), "ob-avatar-lg");
		label.setMinSize(56, 56);
		return label;
	}

	/** Ghi chú nhỏ màu phụ. */
	public static Label note(String text) {
		Label label = Ui.label(text, "ob-note");
		label.setWrapText(true);
		return label;
	}

	/** Khung thông báo có icon (thông tin, cảnh báo, thành công). */
	public static HBox callout(Ikon icon, String text, Tone tone) {
		Label label = new Label(text);
		label.setWrapText(true);
		HBox.setHgrow(label, Priority.ALWAYS);
		HBox box = new HBox(Icons.of(icon, 18), label);
		box.getStyleClass().add("ob-callout");
		if (tone == Tone.WARNING || tone == Tone.SUCCESS) {
			box.getStyleClass().add(tone.styleClass());
		}
		return box;
	}

	/** Tên, chú thích phụ: khối tiêu đề của ngăn kéo chi tiết. */
	public static VBox hero(String name, Node... below) {
		Label title = Ui.label(name, "ob-detail-name");
		title.setWrapText(true);
		VBox box = new VBox(title);
		box.getChildren().addAll(below);
		box.getStyleClass().add("ob-detail-hero");
		return box;
	}
}
