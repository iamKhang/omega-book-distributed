package com.omegabook.fx.theme;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.Base64;
import java.util.Objects;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.prefs.Preferences;

import atlantafx.base.theme.PrimerDark;
import atlantafx.base.theme.PrimerLight;
import javafx.application.Application;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.ReadOnlyObjectProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.collections.ListChangeListener;
import javafx.css.PseudoClass;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.stage.PopupWindow;
import javafx.stage.Window;

/**
 * Theme đang dùng: AtlantaFX Primer sáng/tối làm nền, {@code app.css} của ứng dụng và bảng màu {@link ThemeColors}
 * đặt lên gốc của mọi cửa sổ (kể cả hộp thoại mở sau). Đổi chế độ hay màu là cả ứng dụng đổi ngay. Chỉ dùng trên
 * luồng JavaFX.
 * <p>
 * Chế độ sáng/tối nhớ trong {@link Preferences} của người dùng hệ điều hành; màu nhớ trong file
 * {@link ThemeFile#userFile()}.
 */
public final class Theme {

	private static final Logger LOGGER = Logger.getLogger(Theme.class.getName());
	public static final String STYLESHEET = Theme.class.getResource("app.css").toExternalForm();
	public static final PseudoClass DARK = PseudoClass.getPseudoClass("dark");
	/** Node Preferences; test đặt {@code -Domega.prefs.node=...} để không ghi vào máy thật. */
	public static final String PREFS_NODE_PROPERTY = "omega.prefs.node";
	private static final String MODE_KEY = "theme.mode";
	private static final String DATA_SHEET = "data:text/css;base64,";
	/** Lớp CSS của gốc cửa sổ (tô nền ứng dụng). */
	public static final String WINDOW_CLASS = "ob-window";

	private static final ObjectProperty<ThemeMode> MODE = new SimpleObjectProperty<>(ThemeMode.LIGHT);
	private static final ObjectProperty<ThemeColors> COLORS = new SimpleObjectProperty<>();
	private static Path userFile;
	private static boolean installed;

	private Theme() {
	}

	/** Preferences của client JavaFX (chế độ sáng/tối, mã nhân viên đăng nhập lần trước...). */
	public static Preferences preferences() {
		return Preferences.userRoot().node(System.getProperty(PREFS_NODE_PROPERTY, "omega-book-client-fx"));
	}

	/** Nạp font, màu, chế độ đã nhớ và theo dõi cửa sổ mới. Gọi một lần trên luồng JavaFX trước khi mở cửa sổ. */
	public static void install() {
		if (installed) {
			return;
		}
		installed = true;
		Fonts.load();
		userFile = ThemeFile.userFile();
		COLORS.set(ThemeFile.load(userFile));
		MODE.set(readMode());
		MODE.addListener((obs, old, mode) -> {
			writeMode(mode);
			applyAll();
		});
		COLORS.addListener((obs, old, colors) -> applyAll());
		Window.getWindows().addListener((ListChangeListener<Window>) change -> {
			while (change.next()) {
				change.getAddedSubList().forEach(Theme::apply);
			}
		});
		applyAll();
	}

	private static ThemeMode readMode() {
		try {
			return ThemeMode.valueOf(preferences().get(MODE_KEY, ThemeMode.LIGHT.name()));
		} catch (RuntimeException e) {
			return ThemeMode.LIGHT;
		}
	}

	private static void writeMode(ThemeMode mode) {
		try {
			Preferences preferences = preferences();
			preferences.put(MODE_KEY, mode.name());
			preferences.flush();
		} catch (Exception e) {
			LOGGER.log(Level.FINE, "Không nhớ được chế độ sáng/tối", e);
		}
	}

	public static ObjectProperty<ThemeMode> modeProperty() {
		return MODE;
	}

	public static ThemeMode mode() {
		return MODE.get();
	}

	public static void setMode(ThemeMode mode) {
		MODE.set(Objects.requireNonNull(mode));
	}

	public static void toggleMode() {
		setMode(mode().other());
	}

	public static ReadOnlyObjectProperty<ThemeColors> colorsProperty() {
		return COLORS;
	}

	public static ThemeColors colors() {
		return COLORS.get();
	}

	/** Áp bảng màu ngay cho cả ứng dụng (xem trước); chưa ghi file. */
	public static void preview(ThemeColors colors) {
		COLORS.set(Objects.requireNonNull(colors));
	}

	/** Ghi các màu đang xem trước vào file của người dùng. */
	public static void save() throws IOException {
		ThemeFile.save(userFile(), colors().overrides());
	}

	/** Bỏ các thay đổi chưa lưu: đọc lại file của người dùng. */
	public static void revert() {
		COLORS.set(ThemeFile.load(userFile()));
	}

	public static Path userFile() {
		return userFile == null ? ThemeFile.userFile() : userFile;
	}

	/** Khai báo màu hiện tại (đặt lên gốc của cửa sổ). */
	public static String rootStyle() {
		ThemeColors colors = colors();
		return colors == null ? "" : colors.style(mode());
	}

	private static void applyAll() {
		Application.setUserAgentStylesheet(mode() == ThemeMode.DARK ? new PrimerDark().getUserAgentStylesheet()
				: new PrimerLight().getUserAgentStylesheet());
		for (Window window : Window.getWindows()) {
			apply(window);
		}
	}

	private static void apply(Window window) {
		Scene scene = window.getScene();
		if (scene == null || scene.getRoot() == null) {
			return;
		}
		if (window instanceof PopupWindow) {
			// Menu, gợi ý, bảng chọn: chỉ cần biến màu (CSS của ứng dụng đến từ cửa sổ sở hữu), nền giữ trong suốt.
			scene.getRoot().setStyle(rootStyle());
			scene.getRoot().pseudoClassStateChanged(DARK, mode() == ThemeMode.DARK);
			return;
		}
		apply(scene);
	}

	/**
	 * Biến màu dạng stylesheet {@code data:} để menu, gợi ý, bảng chọn (cửa sổ popup lấy stylesheet của cửa sổ sở hữu)
	 * cũng có biến ngay từ lần tính CSS đầu tiên.
	 */
	static String variablesSheet() {
		String css = ".root { " + rootStyle() + "}";
		return DATA_SHEET + Base64.getEncoder().encodeToString(css.getBytes(StandardCharsets.UTF_8));
	}

	/** Gắn CSS của ứng dụng và bảng màu vào một scene (tự động với mọi cửa sổ; gọi tay khi đổi gốc của scene). */
	public static void apply(Scene scene) {
		if (!scene.getStylesheets().contains(STYLESHEET)) {
			scene.getStylesheets().add(STYLESHEET);
		}
		String sheet = variablesSheet();
		if (!scene.getStylesheets().contains(sheet)) {
			scene.getStylesheets().removeIf(url -> url.startsWith(DATA_SHEET));
			scene.getStylesheets().add(0, sheet);
		}
		Parent root = scene.getRoot();
		if (root != null) {
			if (!root.getStyleClass().contains(WINDOW_CLASS)) {
				root.getStyleClass().add(WINDOW_CLASS);
			}
			root.setStyle(rootStyle());
			root.pseudoClassStateChanged(DARK, mode() == ThemeMode.DARK);
		}
	}
}
