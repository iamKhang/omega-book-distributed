package com.omegabook.fx.screens.promotions;

import java.util.List;
import java.util.Locale;

import org.kordamp.ikonli.Ikon;

import com.omegabook.fx.ui.Icons;
import com.omegabook.fx.ui.Tone;
import com.omegabook.fx.ui.Ui;

import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

/** Mảnh giao diện dùng chung của Khuyến mãi và Voucher: phần chi tiết, ô số liệu, khung xem trước, dòng thời gian. */
public final class PromoParts {

	/** Một mốc trên dòng thời gian (lịch sử chương trình, lịch sử mã). */
	public record Event(String title, String meta, String detail, Tone tone) {
	}

	private PromoParts() {
	}

	public static Label sectionTitle(String text) {
		return Ui.label(text.toUpperCase(Locale.forLanguageTag("vi")), "promo-section-title");
	}

	public static VBox section(String title, Node... content) {
		VBox box = new VBox(sectionTitle(title));
		box.getChildren().addAll(content);
		box.getStyleClass().add("promo-section");
		return box;
	}

	/** Đầu chi tiết: tên lớn, các nhãn, dòng phụ (mã, loại). */
	public static VBox hero(String title, String subtitle, Node... badges) {
		Label name = Ui.label(title, "promo-hero-title");
		name.setId("promo-hero-title");
		name.setWrapText(true);
		HBox badgeRow = new HBox(Ui.SPACE_2, badges);
		badgeRow.getStyleClass().add("promo-badges");
		VBox box = new VBox(badgeRow, name);
		if (subtitle != null && !subtitle.isBlank()) {
			Label sub = Ui.label(subtitle, "promo-hero-sub");
			sub.setWrapText(true);
			box.getChildren().add(sub);
		}
		box.getStyleClass().add("promo-hero");
		return box;
	}

	/** Ô số liệu nhỏ; giá trị có {@code id} để test đọc. {@code tone} {@code null}: màu chữ thường. */
	public static VBox stat(String id, String value, String label, Tone tone) {
		Label valueLabel = Ui.label(value, "promo-stat-value");
		if (id != null) {
			valueLabel.setId(id);
		}
		VBox box = new VBox(valueLabel, Ui.label(label, "promo-stat-label"));
		box.getStyleClass().add("promo-stat");
		if (tone != null) {
			box.getStyleClass().add(tone.styleClass());
		}
		HBox.setHgrow(box, Priority.ALWAYS);
		box.setMaxWidth(Double.MAX_VALUE);
		return box;
	}

	public static HBox stats(Node... stats) {
		HBox row = new HBox(stats);
		row.getStyleClass().add("promo-stats");
		return row;
	}

	public static HBox callout(Ikon icon, String text, Tone tone) {
		Label label = new Label(text);
		label.setWrapText(true);
		label.setMaxWidth(Double.MAX_VALUE);
		HBox.setHgrow(label, Priority.ALWAYS);
		HBox box = new HBox(Icons.of(icon, 18), label);
		box.getStyleClass().add("promo-callout");
		if (tone != null && tone != Tone.INFO) {
			box.getStyleClass().add(tone.styleClass());
		}
		return box;
	}

	public static Label note(String text) {
		Label label = Ui.label(text, "promo-note");
		label.setWrapText(true);
		return label;
	}

	/** Ô có nhãn nhỏ phía trên (không cần kiểm tra từng ô). */
	public static VBox field(String caption, Node control) {
		VBox box = new VBox(2, Ui.label(caption, "ob-field-label"), control);
		return box;
	}

	/** Dòng thời gian dọc: chấm màu, đường nối, tiêu đề, người và lúc nào, nội dung. */
	public static VBox timeline(String id, List<Event> events, String empty) {
		VBox box = new VBox();
		box.setId(id);
		box.getStyleClass().add("promo-timeline");
		if (events.isEmpty()) {
			box.getChildren().add(Ui.label(empty, "text-muted"));
			return box;
		}
		for (int i = 0; i < events.size(); i++) {
			Event event = events.get(i);
			Region dot = new Region();
			dot.getStyleClass().add("promo-event-dot");
			Region line = new Region();
			line.getStyleClass().add("promo-event-line");
			VBox.setVgrow(line, Priority.ALWAYS);
			line.setVisible(i < events.size() - 1);
			VBox rail = new VBox(dot, line);
			rail.setAlignment(Pos.TOP_CENTER);
			rail.getStyleClass().add("promo-event-rail");
			Label title = Ui.label(event.title(), "promo-event-title");
			VBox texts = new VBox(2, title);
			if (event.meta() != null && !event.meta().isBlank()) {
				texts.getChildren().add(Ui.label(event.meta(), "promo-event-meta"));
			}
			if (event.detail() != null && !event.detail().isBlank()) {
				Label detail = Ui.label(event.detail(), "promo-event-detail");
				detail.setWrapText(true);
				texts.getChildren().add(detail);
			}
			texts.getStyleClass().add("promo-event-body");
			HBox.setHgrow(texts, Priority.ALWAYS);
			HBox row = new HBox(Ui.SPACE_3, rail, texts);
			row.getStyleClass().add("promo-event");
			if (event.tone() != null) {
				row.getStyleClass().add(event.tone().styleClass());
			}
			box.getChildren().add(row);
		}
		return box;
	}
}
