package com.omegabook.fx.screens.settings;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.logging.Level;
import java.util.logging.Logger;

import com.omegabook.fx.theme.Colors;
import com.omegabook.fx.theme.Theme;
import com.omegabook.fx.theme.ThemeColors;
import com.omegabook.fx.theme.ThemeFile;
import com.omegabook.fx.theme.ThemeMode;
import com.omegabook.fx.theme.ThemePreset;
import com.omegabook.fx.theme.Token;
import com.omegabook.fx.ui.Card;
import com.omegabook.fx.ui.Dialogs;
import com.omegabook.fx.ui.Icons;
import com.omegabook.fx.ui.Motion;
import com.omegabook.fx.ui.Toasts;
import com.omegabook.fx.ui.Ui;

import atlantafx.base.theme.Styles;
import javafx.beans.value.ChangeListener;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ColorPicker;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;

/**
 * Trang "Giao diện": chế độ sáng/tối, hiệu ứng, mẫu màu có sẵn và chọn từng màu chính. Mọi thay đổi áp ngay cho cả
 * ứng dụng (xem trước); "Lưu" ghi vào file của người dùng ({@link Theme#userFile()}), "Bỏ thay đổi" đọc lại file,
 * "Khôi phục mặc định" bỏ mọi màu tự chọn. Cảnh báo khi chữ và nền không đủ tương phản (WCAG AA).
 * <p>
 * Màu đang chỉnh là của chế độ đang dùng: muốn chỉnh màu chế độ tối thì chuyển sang tối trước (để thấy ngay kết quả).
 */
public final class AppearancePage extends BorderPane {

	private static final Logger LOGGER = Logger.getLogger(AppearancePage.class.getName());

	private final ToggleButton light = new ToggleButton(ThemeMode.LIGHT.displayName(), Icons.of(Icons.LIGHT));
	private final ToggleButton dark = new ToggleButton(ThemeMode.DARK.displayName(), Icons.of(Icons.DARK));
	private final Map<Token, ColorPicker> pickers = new EnumMap<>(Token.class);
	private final Map<Token, Button> resets = new EnumMap<>(Token.class);
	private final Label editing = Ui.label("", "text-muted");
	private final VBox contrast = new VBox(Ui.SPACE_1);
	private final Label unsaved = Ui.label("Có thay đổi chưa lưu", "ob-badge", "warning");
	private final Button save = Ui.primary("Lưu", Icons.SAVE);
	private final Button revert = Ui.button("Bỏ thay đổi", Icons.BACK);
	private final Button reset = Ui.button("Khôi phục mặc định", Icons.REFRESH);

	private final ChangeListener<ThemeColors> colorsListener = (obs, old, colors) -> refresh();
	private final ChangeListener<ThemeMode> modeListener = (obs, old, mode) -> refresh();

	/** Bảng màu đã lưu trong file (để biết có thay đổi chưa lưu). */
	private ThemeColors saved = ThemeFile.load(Theme.userFile());
	private boolean updating;

	public AppearancePage() {
		setId("appearance");

		VBox page = new VBox();
		page.getStyleClass().add("ob-page");
		VBox titles = new VBox(2, Ui.label("Giao diện", "ob-page-title"),
				Ui.label("Đổi chế độ sáng/tối và màu của ứng dụng. Thay đổi hiện ngay; nhấn Lưu để giữ cho lần sau.",
						"ob-page-subtitle"));
		HBox header = new HBox(Ui.SPACE_2, titles, Ui.spacer(), unsaved);
		header.getStyleClass().add("ob-page-header");

		page.getChildren().addAll(header, modeCard(), presetCard(), colorCard(), contrastCard());
		ScrollPane scroll = new ScrollPane(page);
		scroll.setFitToWidth(true);
		scroll.getStyleClass().add("ob-scroll");
		setCenter(scroll);
		// Thanh nút luôn hiện ở dưới (không phải cuộn xuống mới thấy nút Lưu).
		setBottom(footer());

		sceneProperty().addListener((obs, old, scene) -> attach(scene));
		refresh();
	}

	// ---------------------------------------------------------------- các thẻ

	private Card modeCard() {
		ToggleGroup group = new ToggleGroup();
		light.setToggleGroup(group);
		dark.setToggleGroup(group);
		light.setId("appearance-light");
		dark.setId("appearance-dark");
		light.setOnAction(e -> chooseMode(ThemeMode.LIGHT));
		dark.setOnAction(e -> chooseMode(ThemeMode.DARK));
		light.getStyleClass().add(Styles.LEFT_PILL);
		dark.getStyleClass().add(Styles.RIGHT_PILL);
		HBox modes = new HBox(light, dark);

		CheckBox motion = new CheckBox("Hiệu ứng chuyển động (mở ngăn kéo, thông báo)");
		motion.setId("appearance-motion");
		motion.setSelected(Motion.enabled());
		motion.selectedProperty().addListener((obs, old, on) -> Motion.setEnabled(on));

		return new Card("Chế độ", "Chế độ được nhớ trên máy này.").body(new VBox(Ui.SPACE_3, modes, motion));
	}

	private void chooseMode(ThemeMode mode) {
		Theme.setMode(mode);
		// Nút bật/tắt không được bỏ chọn cả hai.
		refresh();
	}

	private Card presetCard() {
		FlowPane presets = new FlowPane(Ui.SPACE_3, Ui.SPACE_3);
		for (ThemePreset preset : ThemePreset.values()) {
			Button button = new Button(preset.displayName(), swatches(preset));
			button.setId("preset-" + preset.name());
			button.getStyleClass().add("ob-preset");
			button.setOnAction(e -> applyPreset(preset));
			presets.getChildren().add(button);
		}
		return new Card("Mẫu màu có sẵn", "Chọn một mẫu rồi tinh chỉnh bên dưới nếu muốn.").body(presets);
	}

	private static HBox swatches(ThemePreset preset) {
		ThemeColors sample = preset.applyTo(Theme.colors());
		ThemeMode mode = preset.preferredMode().orElse(ThemeMode.LIGHT);
		HBox row = new HBox(4);
		for (Token token : List.of(Token.APP_BACKGROUND, Token.SIDEBAR_BACKGROUND, Token.SURFACE, Token.ACCENT)) {
			Region dot = new Region();
			dot.getStyleClass().add("ob-swatch");
			// Ô mẫu tô bằng chính màu của mẫu (dữ liệu, không phải màu giao diện).
			dot.setStyle("-fx-background-color: " + Colors.css(sample.color(mode, token)) + ";");
			row.getChildren().add(dot);
		}
		return row;
	}

	/** Áp một mẫu (xem trước). Mẫu "Tối sâu" chuyển luôn sang chế độ tối. */
	void applyPreset(ThemePreset preset) {
		Theme.preview(preset.applyTo(Theme.colors()));
		preset.preferredMode().ifPresent(Theme::setMode);
		Toasts.info("Đã áp mẫu \"" + preset.displayName() + "\". Nhấn Lưu để giữ.");
	}

	private Card colorCard() {
		GridPane grid = new GridPane();
		grid.setHgap(Ui.SPACE_3);
		grid.setVgap(Ui.SPACE_2);
		int row = 0;
		for (Token token : Token.values()) {
			if (!token.editable()) {
				continue;
			}
			ColorPicker picker = new ColorPicker();
			picker.setId("color-" + token.key().replace('.', '-'));
			picker.getStyleClass().add(ColorPicker.STYLE_CLASS_BUTTON);
			picker.setPrefWidth(180);
			picker.valueProperty().addListener((obs, old, color) -> pick(token, color));
			Button undo = Ui.iconButton(Icons.REFRESH, "Dùng màu mặc định");
			undo.setOnAction(e -> Theme.preview(Theme.colors().without(Theme.mode(), token)));
			pickers.put(token, picker);
			resets.put(token, undo);
			grid.addRow(row++, Ui.label(token.label()), picker, undo);
		}
		return new Card("Màu", null).body(new VBox(Ui.SPACE_3, editing, grid));
	}

	private void pick(Token token, Color color) {
		if (updating || color == null) {
			return;
		}
		Theme.preview(Theme.colors().with(Theme.mode(), token, color));
	}

	private Card contrastCard() {
		contrast.setId("appearance-contrast");
		return new Card("Độ tương phản", "Kiểm tra theo chuẩn WCAG AA để chữ dễ đọc.").body(contrast);
	}

	private HBox footer() {
		save.setId("appearance-save");
		revert.setId("appearance-revert");
		reset.setId("appearance-reset");
		save.setOnAction(e -> save());
		revert.setOnAction(e -> {
			Theme.revert();
			saved = Theme.colors();
		});
		reset.setOnAction(e -> {
			if (Dialogs.confirm(this, "Khôi phục màu mặc định",
					"Bỏ mọi màu tự chọn của cả chế độ sáng và tối?",
					"Màu mặc định được áp ngay; nhấn Lưu để xoá hẳn màu tự chọn trong file.", "Khôi phục")) {
				Theme.preview(Theme.colors().reset());
			}
		});
		Label path = Ui.label("File màu: " + Theme.userFile(), "text-muted", "text-xs");
		path.setId("appearance-file");
		path.setWrapText(true);
		HBox footer = new HBox(Ui.SPACE_2, path, Ui.spacer(), reset, revert, save);
		footer.getStyleClass().add("ob-action-bar");
		return footer;
	}

	void save() {
		try {
			Theme.save();
			saved = Theme.colors();
			Toasts.success("Đã lưu giao diện");
			refresh();
		} catch (Exception e) {
			LOGGER.log(Level.WARNING, "Không lưu được file màu", e);
			Toasts.error("Không lưu được file màu: " + e.getMessage());
		}
	}

	// ---------------------------------------------------------------- cập nhật

	private void attach(Scene scene) {
		Theme.colorsProperty().removeListener(colorsListener);
		Theme.modeProperty().removeListener(modeListener);
		if (scene != null) {
			Theme.colorsProperty().addListener(colorsListener);
			Theme.modeProperty().addListener(modeListener);
			refresh();
		}
	}

	private void refresh() {
		ThemeColors colors = Theme.colors();
		ThemeMode mode = Theme.mode();
		if (colors == null) {
			return;
		}
		updating = true;
		try {
			light.setSelected(mode == ThemeMode.LIGHT);
			dark.setSelected(mode == ThemeMode.DARK);
			editing.setText("Đang chỉnh màu của chế độ " + mode.displayName().toLowerCase(java.util.Locale.ROOT)
					+ ". Chuyển chế độ ở trên để chỉnh màu của chế độ còn lại.");
			pickers.forEach((token, picker) -> {
				Color color = colors.color(mode, token);
				if (!color.equals(picker.getValue())) {
					picker.setValue(color);
				}
				resets.get(token).setDisable(!colors.isOverridden(mode, token));
			});
		} finally {
			updating = false;
		}
		contrast.getChildren().clear();
		List<ThemeColors.ContrastWarning> warnings = colors.contrastWarnings(mode);
		if (warnings.isEmpty()) {
			Label ok = new Label("Mọi cặp chữ/nền đều đạt chuẩn tương phản WCAG AA.", Icons.of(Icons.SUCCESS));
			ok.getStyleClass().add("ob-contrast-ok");
			contrast.getChildren().add(ok);
		} else {
			for (ThemeColors.ContrastWarning warning : warnings) {
				Label bad = new Label(warning.message(), Icons.of(Icons.WARNING));
				bad.getStyleClass().addAll("ob-contrast-bad", "contrast-warning");
				bad.setWrapText(true);
				contrast.getChildren().add(bad);
			}
		}
		boolean dirty = saved == null || !colors.overrides().equals(saved.overrides());
		Ui.show(dirty, unsaved);
		revert.setDisable(!dirty);
	}

	/** Có thay đổi chưa lưu (cho test). */
	public boolean isDirty() {
		return unsaved.isVisible();
	}
}
