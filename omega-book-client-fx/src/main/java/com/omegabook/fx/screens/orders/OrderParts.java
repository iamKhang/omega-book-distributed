package com.omegabook.fx.screens.orders;

import java.util.List;
import java.util.Locale;
import java.util.Set;

import org.kordamp.ikonli.Ikon;

import com.omegabook.client.format.Formats;
import com.omegabook.fx.ui.Icons;
import com.omegabook.fx.ui.StatusBadge;
import com.omegabook.fx.ui.Toasts;
import com.omegabook.fx.ui.Tone;
import com.omegabook.fx.ui.Ui;

import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.input.ClipboardContent;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

/** Mảnh giao diện dùng chung trong phần chi tiết của Đơn bán, Đổi trả, Hoàn tiền. */
public final class OrderParts {

	private static final Locale VI = Locale.forLanguageTag("vi");

	private OrderParts() {
	}

	/** Một phần của ngăn kéo chi tiết: tiêu đề nhỏ viết hoa và nội dung. */
	public static VBox section(String title, Node... content) {
		VBox box = new VBox(Ui.label(title.toUpperCase(VI), "orders-section-title"));
		box.getChildren().addAll(content);
		box.getStyleClass().add("orders-section");
		return box;
	}

	public static HBox badges(Node... badges) {
		HBox row = new HBox();
		row.getStyleClass().add("orders-badges");
		row.getChildren().addAll(badges);
		return row;
	}

	public static StatusBadge badge(String text, Tone tone) {
		return new StatusBadge(text, tone);
	}

	/** Tiêu đề lớn của chi tiết (mã chứng từ), dòng phụ và nhãn trạng thái. */
	public static VBox hero(String title, String subtitle, Node... below) {
		Label head = Ui.label(title, "orders-hero-title");
		head.setWrapText(true);
		VBox box = new VBox(head);
		if (subtitle != null && !subtitle.isEmpty()) {
			box.getChildren().add(Ui.label(subtitle, "orders-hero-sub"));
		}
		box.getChildren().addAll(below);
		box.getStyleClass().add("orders-hero");
		return box;
	}

	public static Label note(String text) {
		Label label = Ui.label(text, "orders-note");
		label.setWrapText(true);
		return label;
	}

	/** Khung thông báo có icon; màu theo {@code tone} (thông tin, cảnh báo, thành công, lỗi). */
	public static HBox callout(Ikon icon, String text, Tone tone) {
		Label label = new Label(text);
		label.setWrapText(true);
		label.setMaxWidth(Double.MAX_VALUE);
		HBox.setHgrow(label, Priority.ALWAYS);
		HBox box = new HBox(Icons.of(icon, 18), label);
		box.getStyleClass().add("orders-callout");
		if (tone == Tone.WARNING || tone == Tone.SUCCESS || tone == Tone.DANGER) {
			box.getStyleClass().add(tone.styleClass());
		}
		return box;
	}

	/** Khối số tiền lớn (hoàn cho khách, khách trả thêm, khách đã trả). */
	public static VBox money(String id, OrderText.Headline headline) {
		return money(id, headline.label(), Formats.money(headline.amount()), headline.caption(), headline.tone());
	}

	public static VBox money(String id, String label, String value, String caption, Tone tone) {
		Label valueLabel = Ui.label(value, "orders-money-value");
		valueLabel.setId(id);
		VBox box = new VBox(Ui.label(label, "orders-money-label"), valueLabel);
		if (caption != null && !caption.isEmpty()) {
			Label small = Ui.label(caption, "orders-money-caption");
			small.setWrapText(true);
			box.getChildren().add(small);
		}
		box.getStyleClass().add("orders-money");
		if (tone != null && tone != Tone.NEUTRAL) {
			box.getStyleClass().add(tone.styleClass());
		}
		box.setMaxWidth(Double.MAX_VALUE);
		return box;
	}

	/** Bảng hai cột nhãn – số tiền (canh phải). Mỗi phần tử là {nhãn, giá trị}. */
	public static GridPane breakdown(List<String[]> rows) {
		GridPane grid = new GridPane();
		grid.getStyleClass().add("orders-breakdown");
		ColumnConstraints left = new ColumnConstraints();
		left.setHgrow(Priority.ALWAYS);
		ColumnConstraints right = new ColumnConstraints();
		right.setHalignment(javafx.geometry.HPos.RIGHT);
		grid.getColumnConstraints().addAll(left, right);
		for (int i = 0; i < rows.size(); i++) {
			grid.add(Ui.label(rows.get(i)[0], "orders-breakdown-label"), 0, i);
			grid.add(Ui.label(rows.get(i)[1], "orders-breakdown-value"), 1, i);
		}
		return grid;
	}

	/**
	 * Bảng nhỏ chỉ đọc (dòng hàng trong chi tiết). {@code numeric}: chỉ số các cột canh phải. Ô đầu mỗi dòng có thể
	 * kèm dòng phụ (mã sản phẩm, ghi chú) sau kí tự xuống dòng.
	 */
	public static GridPane table(List<String> headers, Set<Integer> numeric, List<List<String>> rows) {
		GridPane grid = new GridPane();
		grid.getStyleClass().add("orders-mini-table");
		for (int c = 0; c < headers.size(); c++) {
			ColumnConstraints constraint = new ColumnConstraints();
			if (c == 0) {
				constraint.setHgrow(Priority.ALWAYS);
				constraint.setMinWidth(120);
			}
			if (numeric.contains(c)) {
				constraint.setHalignment(javafx.geometry.HPos.RIGHT);
			}
			grid.getColumnConstraints().add(constraint);
			grid.add(Ui.label(headers.get(c), "orders-mini-head"), c, 0);
		}
		for (int r = 0; r < rows.size(); r++) {
			List<String> row = rows.get(r);
			for (int c = 0; c < row.size(); c++) {
				Node cell;
				String text = row.get(c);
				if (c == 0 && text.contains("\n")) {
					String[] parts = text.split("\n", 2);
					Label main = new Label(parts[0]);
					main.setWrapText(true);
					cell = new VBox(1, main, Ui.label(parts[1], "orders-mini-sub"));
				} else {
					Label label = new Label(text);
					label.setWrapText(c == 0);
					cell = label;
				}
				VBox box = new VBox(cell);
				box.getStyleClass().add("orders-mini-cell");
				if (numeric.contains(c)) {
					box.getStyleClass().add("number");
					box.setAlignment(javafx.geometry.Pos.CENTER_RIGHT);
				}
				box.setMaxWidth(Double.MAX_VALUE);
				grid.add(box, c, r + 1);
			}
		}
		return grid;
	}

	/** Giá trị có nút sao chép (số tài khoản, tên chủ tài khoản). */
	public static HBox copyRow(String label, String value, String id) {
		Label valueLabel = Ui.label(value, "orders-copy-value");
		valueLabel.setId(id);
		Button copy = Ui.iconButton(org.kordamp.ikonli.material2.Material2OutlinedAL.CONTENT_COPY, "Sao chép " + label
				.toLowerCase(VI));
		copy.setId(id + "-copy");
		copy.setOnAction(e -> copy(value, "Đã sao chép " + label.toLowerCase(VI) + " " + value));
		VBox texts = new VBox(2, Ui.label(label, "ob-detail-label"), valueLabel);
		HBox row = new HBox(texts, Ui.spacer(), copy);
		row.getStyleClass().add("orders-copy-row");
		return row;
	}

	/** Chép chữ vào bộ nhớ tạm của hệ điều hành và báo. */
	public static void copy(String text, String message) {
		ClipboardContent content = new ClipboardContent();
		content.putString(text);
		javafx.scene.input.Clipboard.getSystemClipboard().setContent(content);
		Toasts.info(message);
	}
}
