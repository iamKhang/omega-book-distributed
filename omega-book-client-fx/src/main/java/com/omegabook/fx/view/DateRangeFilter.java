package com.omegabook.fx.view;

import java.time.LocalDate;

import com.omegabook.client.format.Formats;
import com.omegabook.client.report.ReportPeriod;
import com.omegabook.fx.ui.DatePickers;
import com.omegabook.fx.ui.Toasts;
import com.omegabook.fx.ui.Ui;

import atlantafx.base.theme.Styles;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.CustomMenuItem;
import javafx.scene.control.DatePicker;
import javafx.scene.control.MenuButton;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;

/** Chip lọc khoảng ngày "Ngày: Tất cả ▾": chọn nhanh (hôm nay, 7 ngày, tháng này, tháng trước) hoặc hai ô ngày. */
public final class DateRangeFilter implements Filter {

	/** Khoảng ngày, mỗi đầu có thể {@code null} (không giới hạn). */
	public record Range(LocalDate from, LocalDate to) {
		public static final Range ALL = new Range(null, null);
	}

	private final String name;
	private final MenuButton button = new MenuButton();
	private final DatePicker from = DatePickers.create();
	private final DatePicker to = DatePickers.create();
	private Range range = Range.ALL;
	private Runnable onChange = () -> {
	};

	public DateRangeFilter(String name) {
		this.name = name;
		button.getStyleClass().add("ob-chip");
		button.setId("filter-" + Ui.slug(name));
		FlowPane presets = new FlowPane(Ui.SPACE_1, Ui.SPACE_1);
		for (ReportPeriod period : new ReportPeriod[] { ReportPeriod.TODAY, ReportPeriod.LAST_7_DAYS,
				ReportPeriod.THIS_MONTH, ReportPeriod.LAST_MONTH }) {
			Button preset = new Button(period.displayName());
			preset.getStyleClass().addAll(Styles.SMALL, Styles.FLAT);
			preset.setOnAction(e -> {
				ReportPeriod.Range r = period.range(LocalDate.now());
				apply(new Range(r.from(), r.to()));
			});
			presets.getChildren().add(preset);
		}
		Button apply = new Button("Áp dụng");
		apply.getStyleClass().addAll(Styles.ACCENT, Styles.SMALL);
		apply.setOnAction(e -> {
			LocalDate f = DatePickers.commit(from);
			LocalDate t = DatePickers.commit(to);
			if (f != null && t != null && f.isAfter(t)) {
				Toasts.warning("Ngày bắt đầu phải trước hoặc bằng ngày kết thúc");
				return;
			}
			apply(new Range(f, t));
		});
		Button clear = new Button("Bỏ lọc");
		clear.getStyleClass().addAll(Styles.SMALL, Styles.FLAT);
		clear.setOnAction(e -> apply(Range.ALL));
		VBox box = new VBox(Ui.SPACE_2, presets, new HBox(Ui.SPACE_2, from, to), Ui.row(Ui.SPACE_2, clear,
				Ui.spacer(), apply));
		box.setPrefWidth(330);
		CustomMenuItem item = new CustomMenuItem(box, false);
		button.getItems().add(item);
		render();
	}

	private void apply(Range value) {
		set(value);
		button.hide();
		onChange.run();
	}

	/** Đặt khoảng ngày (không báo thay đổi). */
	public void set(Range value) {
		range = value == null ? Range.ALL : value;
		from.setValue(range.from());
		to.setValue(range.to());
		render();
	}

	private void render() {
		String text;
		if (range.from() == null && range.to() == null) {
			text = "Tất cả";
		} else if (range.from() != null && range.from().equals(range.to())) {
			text = Formats.date(range.from());
		} else {
			text = (range.from() == null ? "…" : Formats.date(range.from())) + " – "
					+ (range.to() == null ? "…" : Formats.date(range.to()));
		}
		button.setText(name + ": " + text);
		button.getStyleClass().remove("active");
		if (active()) {
			button.getStyleClass().add("active");
		}
	}

	@Override
	public Range value() {
		return range;
	}

	@Override
	public boolean active() {
		return !Range.ALL.equals(range);
	}

	@Override
	public void reset() {
		set(Range.ALL);
	}

	@Override
	public Node node() {
		return button;
	}

	@Override
	public void setOnChange(Runnable action) {
		onChange = action == null ? () -> {
		} : action;
	}
}
