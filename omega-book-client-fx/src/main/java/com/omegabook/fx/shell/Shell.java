package com.omegabook.fx.shell;

import java.util.ArrayList;
import java.util.List;

import com.omegabook.client.menu.Feature;
import com.omegabook.client.session.ClientContext;
import com.omegabook.client.session.RegisterPreference;
import com.omegabook.common.dto.auth.EmployeeDto;
import com.omegabook.common.dto.cash.RegisterDto;
import com.omegabook.common.enums.Permission;
import com.omegabook.fx.concurrent.Tasks;
import com.omegabook.fx.screens.dev.GalleryPage;
import com.omegabook.fx.screens.home.HomeController;
import com.omegabook.fx.screens.settings.AppearancePage;
import com.omegabook.fx.theme.Theme;
import com.omegabook.fx.theme.ThemeMode;
import com.omegabook.fx.ui.Icons;
import com.omegabook.fx.update.UpdateBanner;
import com.omegabook.fx.ui.Motion;
import com.omegabook.fx.ui.Toasts;
import com.omegabook.fx.ui.Ui;

import javafx.beans.value.ChangeListener;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;
import javafx.scene.control.SeparatorMenuItem;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyCodeCombination;
import javafx.scene.input.KeyCombination;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

/**
 * Cửa sổ chính sau khi đăng nhập: thanh bên (menu theo quyền), thanh trên (tìm nhanh Ctrl+K, cửa hàng, trạng thái ca,
 * sáng/tối, người dùng), vùng nội dung đổi theo mục được chọn. Chỉ dùng trên luồng JavaFX.
 */
public final class Shell extends BorderPane {

	public static final String APPEARANCE = "appearance";
	private static final KeyCombination PALETTE_KEY = new KeyCodeCombination(KeyCode.K, KeyCombination.SHORTCUT_DOWN);
	private static final KeyCombination SIDEBAR_KEY = new KeyCodeCombination(KeyCode.B, KeyCombination.SHORTCUT_DOWN);

	private final Runnable logout;
	private final boolean dev;
	private final Sidebar sidebar;
	private final StackPane content = new StackPane();
	private final CommandPalette palette;
	private final Label cashStatus = new Label("Ca thu ngân");
	private final HBox cashChip;
	private final UpdateBanner updateBanner = new UpdateBanner();
	private final Button themeToggle = Ui.iconButton(Icons.DARK, "Đổi sáng/tối");
	private final ChangeListener<ThemeMode> modeListener = (obs, old, mode) -> updateThemeIcon();
	private final ChangeListener<Scene> sceneListener = (obs, old, scene) -> {
		if (old != null) {
			old.getAccelerators().remove(PALETTE_KEY);
			old.getAccelerators().remove(SIDEBAR_KEY);
		}
		if (scene != null) {
			scene.getAccelerators().put(PALETTE_KEY, this::openPalette);
			scene.getAccelerators().put(SIDEBAR_KEY, this::toggleSidebar);
		}
	};
	private String current;

	/** @param logout đăng xuất (do ứng dụng làm: đóng phiên trên server, về màn hình đăng nhập) */
	public Shell(Runnable logout, boolean dev) {
		this.logout = logout;
		this.dev = dev;
		setId("shell");
		sidebar = new Sidebar(this::open, dev);
		palette = new CommandPalette(this::commands);
		cashChip = chip(Icons.REGISTER, cashStatus);
		cashChip.setId("cash-status");
		content.getStyleClass().add("ob-content");
		content.setId("content");
		setLeft(sidebar);
		setTop(new VBox(topBar(), updateBanner));
		setCenter(content);
		Theme.modeProperty().addListener(modeListener);
		sceneProperty().addListener(sceneListener);
		updateThemeIcon();
		sidebar.rebuild(Feature::allowed);
		openHome();
		refreshCashStatus();
	}

	private Node topBar() {
		Button collapse = Ui.iconButton(Icons.MENU, "Thu gọn/mở rộng menu (Ctrl+B)");
		collapse.setId("sidebar-toggle");
		collapse.setOnAction(e -> toggleSidebar());

		Button search = new Button("Tìm nhanh màn hình, lệnh…", Icons.of(Icons.SEARCH));
		search.setId("quick-search");
		search.getStyleClass().add("ob-search-trigger");
		search.setMaxWidth(420);
		Label shortcut = Ui.label("Ctrl K", "ob-kbd");
		search.setOnAction(e -> openPalette());
		HBox searchBox = Ui.row(0, search);
		search.setContentDisplay(javafx.scene.control.ContentDisplay.LEFT);
		StackPane searchStack = new StackPane(searchBox, shortcut);
		StackPane.setAlignment(shortcut, javafx.geometry.Pos.CENTER_RIGHT);
		StackPane.setMargin(shortcut, new javafx.geometry.Insets(0, 10, 0, 0));
		shortcut.setMouseTransparent(true);
		searchStack.setMaxWidth(420);

		EmployeeDto employee = ClientContext.employee();
		Label store = new Label(employee == null || employee.storeName() == null ? "Chưa có cửa hàng"
				: employee.storeName());
		HBox storeChip = chip(Icons.STORE, store);
		storeChip.setId("store-chip");
		Ui.show(ClientContext.canAnywhere(Permission.SALE_CREATE), cashChip);
		cashChip.setOnMouseClicked(e -> refreshCashStatus());

		themeToggle.setId("theme-toggle");
		themeToggle.setOnAction(e -> Theme.toggleMode());

		HBox bar = new HBox(collapse, searchStack, Ui.spacer(), storeChip, cashChip, themeToggle, userMenu(employee));
		bar.getStyleClass().add("ob-topbar");
		return bar;
	}

	private static HBox chip(org.kordamp.ikonli.Ikon icon, Label text) {
		HBox chip = new HBox(Icons.of(icon), text);
		chip.getStyleClass().add("ob-topbar-chip");
		return chip;
	}

	private MenuButton userMenu(EmployeeDto employee) {
		String name = employee == null ? "" : employee.name();
		Label avatar = Ui.label(Ui.initials(name), "ob-avatar");
		Label nameLabel = Ui.label(name, "text-strong");
		Label title = Ui.label(employee == null || employee.title() == null ? "" : employee.title(), "text-muted",
				"text-xs");
		VBox names = new VBox(0, nameLabel, title);
		MenuButton menu = new MenuButton(null, Ui.row(Ui.SPACE_2, avatar, names));
		menu.setId("user-menu");
		menu.getStyleClass().add("ob-user-button");
		MenuItem appearance = new MenuItem("Giao diện", Icons.of(Icons.PALETTE));
		appearance.setId("menu-appearance");
		appearance.setOnAction(e -> openAppearance());
		MenuItem theme = new MenuItem("Đổi sáng/tối", Icons.of(Icons.DARK));
		theme.setOnAction(e -> Theme.toggleMode());
		MenuItem out = new MenuItem("Đăng xuất", Icons.of(Icons.LOGOUT));
		out.setId("menu-logout");
		out.setOnAction(e -> requestLogout());
		menu.getItems().addAll(appearance, theme);
		if (dev) {
			MenuItem gallery = new MenuItem("Mẫu giao diện", Icons.of(Icons.WIDGETS));
			gallery.setOnAction(e -> openGallery());
			menu.getItems().add(gallery);
		}
		menu.getItems().addAll(new SeparatorMenuItem(), out);
		return menu;
	}

	private void updateThemeIcon() {
		boolean dark = Theme.mode() == ThemeMode.DARK;
		themeToggle.setGraphic(Icons.of(dark ? Icons.LIGHT : Icons.DARK, 18));
		themeToggle.getTooltip().setText(dark ? "Chuyển sang sáng" : "Chuyển sang tối");
	}

	// ---------------------------------------------------------------- điều hướng

	/** Mở theo khoá: {@link Sidebar#HOME}, {@link Sidebar#GALLERY}, {@link #APPEARANCE} hoặc tên {@link Feature}. */
	public void open(String key) {
		switch (key) {
		case Sidebar.HOME -> openHome();
		case Sidebar.GALLERY -> openGallery();
		case APPEARANCE -> openAppearance();
		default -> open(Feature.valueOf(key));
		}
	}

	/** Mở màn hình của một chức năng (chặn tập trung theo quyền, như menu Swing). */
	public void open(Feature feature) {
		if (!feature.allowed()) {
			Toasts.info("Tài khoản của bạn không thể sử dụng chức năng này");
			sidebar.select(current);
			return;
		}
		show(feature.name(), Screens.create(feature));
	}

	public void openHome() {
		show(Sidebar.HOME, HomeController.create(this::open));
	}

	public void openAppearance() {
		show(APPEARANCE, new AppearancePage());
	}

	public void openGallery() {
		if (dev) {
			show(Sidebar.GALLERY, new GalleryPage());
		}
	}

	private void show(String key, Node node) {
		current = key;
		sidebar.select(key);
		content.getChildren().setAll(node);
		Motion.enter(node, 6);
	}

	/** Khoá của màn hình đang mở. */
	public String current() {
		return current;
	}

	public Node currentPage() {
		return content.getChildren().isEmpty() ? null : content.getChildren().get(0);
	}

	/** Quyền vừa đổi: dựng lại menu; màn hình đang mở mà hết quyền thì về Trang chủ. */
	public void refreshAccess() {
		sidebar.rebuild(Feature::allowed);
		Ui.show(ClientContext.canAnywhere(Permission.SALE_CREATE), cashChip);
		if (current != null && !Sidebar.HOME.equals(current) && !APPEARANCE.equals(current)
				&& !Sidebar.GALLERY.equals(current) && !Feature.valueOf(current).allowed()) {
			openHome();
		} else {
			sidebar.select(current);
		}
	}

	public void openPalette() {
		if (!palette.isOpen()) {
			palette.open();
		}
	}

	private void toggleSidebar() {
		sidebar.toggleCollapsed();
	}

	private List<Command> commands() {
		List<Command> result = new ArrayList<>();
		result.add(new Command("Trang chủ", "Chung", Icons.HOME, this::openHome));
		for (Feature feature : Feature.sidebarOrder()) {
			if (feature.allowed()) {
				result.add(new Command(feature.title(), feature.area().displayName(), Icons.feature(feature),
						() -> open(feature)));
			}
		}
		result.add(new Command("Giao diện: màu, sáng/tối", "Cài đặt", Icons.PALETTE, this::openAppearance));
		result.add(new Command("Đổi sáng/tối", "Cài đặt", Icons.DARK, Theme::toggleMode));
		if (dev) {
			result.add(new Command("Mẫu giao diện", "Phát triển", Icons.WIDGETS, this::openGallery));
		}
		result.add(new Command("Đăng xuất", "Tài khoản", Icons.LOGOUT, this::requestLogout));
		return result;
	}

	// ---------------------------------------------------------------- nhắc trước khi đăng xuất (FX1)

	private static final List<java.util.function.Supplier<String>> LOGOUT_WARNINGS =
			new java.util.concurrent.CopyOnWriteArrayList<>();

	/**
	 * Đăng ký một lời nhắc trước khi đăng xuất (ví dụ quầy còn ca đang mở). {@code warning} trả về câu nhắc, hoặc
	 * {@code null} nếu không có gì cần nhắc. Trả về việc gỡ lời nhắc.
	 */
	public static Runnable addLogoutWarning(java.util.function.Supplier<String> warning) {
		LOGOUT_WARNINGS.add(warning);
		return () -> LOGOUT_WARNINGS.remove(warning);
	}

	private static final List<java.util.function.Supplier<String>> UPDATE_BLOCKERS =
			new java.util.concurrent.CopyOnWriteArrayList<>();

	/**
	 * Đăng ký một điều kiện chặn khởi động lại để cập nhật (ví dụ đang thanh toán, giỏ hàng chưa lưu tạm).
	 * {@code blocker} trả về lí do, hoặc {@code null} nếu không chặn. Trả về việc gỡ điều kiện.
	 */
	public static Runnable addUpdateBlocker(java.util.function.Supplier<String> blocker) {
		UPDATE_BLOCKERS.add(blocker);
		return () -> UPDATE_BLOCKERS.remove(blocker);
	}

	/** Lí do đầu tiên chưa khởi động lại để cập nhật được, {@code null} nếu được. */
	public static String updateBlocker() {
		for (java.util.function.Supplier<String> blocker : UPDATE_BLOCKERS) {
			String reason = blocker.get();
			if (reason != null) {
				return reason;
			}
		}
		return null;
	}

	/** Các lời nhắc trước khi đăng xuất đang có (ví dụ quầy còn ca đang mở). */
	public static List<String> logoutWarnings() {
		List<String> result = new java.util.ArrayList<>();
		for (java.util.function.Supplier<String> warning : LOGOUT_WARNINGS) {
			String message = warning.get();
			if (message != null) {
				result.add(message);
			}
		}
		return result;
	}

	/** Đăng xuất từ menu người dùng hoặc Ctrl+K: có lời nhắc thì hỏi lại trước. Không có lời nhắc: như trước. */
	private void requestLogout() {
		for (java.util.function.Supplier<String> warning : LOGOUT_WARNINGS) {
			String message = warning.get();
			if (message != null && !com.omegabook.fx.ui.Dialogs.confirm(this, "Đăng xuất", message,
					"Đăng xuất không kết ca: hãy kết ca trước nếu bạn hết ca làm việc.", "Vẫn đăng xuất")) {
				return;
			}
		}
		logout.run();
	}

	/** Dải báo có phiên bản mới (ẩn khi không có). */
	public UpdateBanner updateBanner() {
		return updateBanner;
	}

	public Sidebar sidebar() {
		return sidebar;
	}

	public CommandPalette palette() {
		return palette;
	}

	// ---------------------------------------------------------------- ca thu ngân

	/**
	 * Trạng thái ca của quầy máy này (cùng quy tắc chọn quầy với bản Swing): chỉ để xem. Mở ca, nộp tiền, kết ca làm ở
	 * màn hình Bán hàng (giai đoạn FX1).
	 */
	public void refreshCashStatus() {
		if (!ClientContext.canAnywhere(Permission.SALE_CREATE)) {
			return;
		}
		cashStatus.setText("Đang tải ca…");
		Tasks.call(() -> ClientContext.api().registers(null)).onSuccess(registers -> {
			RegisterDto register = currentRegister(registers);
			if (register == null) {
				cashStatus.setText("Chưa chọn quầy");
			} else if (register.openSessionId() != null) {
				cashStatus.setText(register.name() + " · đang mở ca");
			} else {
				cashStatus.setText(register.name() + " · chưa mở ca");
			}
		}).onError(error -> cashStatus.setText("Không tải được ca")).start();
	}

	/** Quầy của máy này: quầy đã chọn, hoặc quầy duy nhất đang dùng (không ghi nhớ ở đây). */
	static RegisterDto currentRegister(List<RegisterDto> registers) {
		String preferred = RegisterPreference.current();
		List<RegisterDto> active = registers.stream().filter(RegisterDto::active).toList();
		for (RegisterDto register : active) {
			if (register.registerId().equals(preferred)) {
				return register;
			}
		}
		return active.size() == 1 ? active.get(0) : null;
	}

	/** Gỡ các listener toàn cục (gọi khi đăng xuất, trước khi bỏ cửa sổ chính). */
	public void dispose() {
		Theme.modeProperty().removeListener(modeListener);
		palette.close();
		if (getScene() != null) {
			getScene().getAccelerators().remove(PALETTE_KEY);
			getScene().getAccelerators().remove(SIDEBAR_KEY);
		}
		sceneProperty().removeListener(sceneListener);
		updateBanner.dispose();
		content.getChildren().clear();
	}
}
