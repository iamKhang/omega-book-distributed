package com.omegabook.fx.app;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.testfx.api.FxRobot;
import org.testfx.api.FxToolkit;

import com.omegabook.client.session.ClientContext;
import com.omegabook.common.enums.Permission;
import com.omegabook.fx.screens.login.LoginController;
import com.omegabook.fx.shell.Shell;
import com.omegabook.fx.shell.Sidebar;
import com.omegabook.fx.testing.Fx;
import com.omegabook.fx.testing.StubServer;
import com.omegabook.fx.theme.Theme;
import com.omegabook.fx.theme.ThemeMode;
import com.omegabook.fx.ui.Toasts;

import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.input.KeyCode;

/**
 * Cả ứng dụng chạy không màn hình với máy chủ giả: đăng nhập, menu theo quyền, bảng lệnh, sáng/tối, làm mới quyền,
 * hết phiên, đăng xuất.
 */
class AppFlowTest {

	private final FxRobot robot = new FxRobot();
	private StubServer server;
	private OmegaBookApp app;

	@BeforeAll
	static void toolkit() {
		Fx.start();
	}

	@BeforeEach
	void launch() throws Exception {
		server = new StubServer().install();
		server.setAccess(StubServer.access(Permission.BILL_VIEW));
		Theme.preferences().remove(LoginController.REMEMBERED_ID);
		Theme.preferences().remove("theme.mode");
		app = (OmegaBookApp) FxToolkit.setupApplication(OmegaBookApp.class);
		Fx.run(() -> Theme.setMode(ThemeMode.LIGHT));
	}

	@AfterEach
	void close() throws Exception {
		FxToolkit.cleanupApplication(app);
		FxToolkit.cleanupStages();
		ClientContext.endSession();
		server.close();
	}

	private void login(String id, String password) {
		robot.clickOn("#login-employee").eraseText(20).write(id);
		robot.clickOn("#login-password").write(password);
		robot.clickOn("#login-submit");
	}

	private void loginAndWait() {
		login("NV0001", StubServer.PASSWORD);
		Fx.waitUntil("vào cửa sổ chính", () -> app.shell() != null);
	}

	private Shell shell() {
		return app.shell();
	}

	@Test
	void wrongPasswordShowsInlineErrorThenLoginOpensShellAndRemembersId() {
		login("NV0001", "sai");
		Fx.waitUntil("báo sai mật khẩu", () -> robot.lookup("#login-error").queryAs(Label.class).isVisible());
		assertTrue(robot.lookup("#login-error").queryAs(Label.class).getText().contains("không chính xác"));
		assertTrue(robot.lookup("#login-server").queryAs(Label.class).getText().contains(server.uri().toString()));

		robot.clickOn("#login-password").eraseText(10).write(StubServer.PASSWORD).type(KeyCode.ENTER);
		try {
			Fx.waitUntil("vào cửa sổ chính", () -> app.shell() != null);
		} catch (AssertionError e) {
			throw new AssertionError(server.requests() + " / mật khẩu ô: "
					+ robot.lookup("#login-password").queryAs(javafx.scene.control.PasswordField.class).getText(), e);
		}
		assertTrue(ClientContext.isLoggedIn());
		assertEquals("NV0001", Theme.preferences().get(LoginController.REMEMBERED_ID, ""));
		assertEquals(Sidebar.HOME, Fx.call(() -> shell().current()));
		assertNotNull(robot.lookup("#home").tryQuery().orElse(null));
		// Không có quyền xem số liệu nào: khối "Hôm nay" bị ẩn, không gọi API thống kê.
		assertTrue(robot.lookup("#kpi-sales").tryQuery().isEmpty());
		assertTrue(robot.lookup("#quick-BILLS").tryQuery().isPresent());
		assertTrue(robot.lookup("#quick-SALES").tryQuery().isEmpty());
		assertFalse(server.received("GET /api/reports"));
	}

	@Test
	void sidebarShowsOnlyPermittedFeatures() {
		loginAndWait();
		List<String> keys = Fx.call(() -> shell().sidebar().keys());
		assertTrue(keys.contains(Sidebar.HOME));
		assertTrue(keys.contains("BILLS"), keys.toString());
		assertTrue(keys.contains("PRODUCTS"), "chức năng không cần quyền riêng");
		assertFalse(keys.contains("SALES"), keys.toString());
		assertFalse(keys.contains("EMPLOYEES"), keys.toString());
		assertFalse(keys.contains("SALES_REPORT"), keys.toString());
		assertFalse(keys.contains(Sidebar.GALLERY), "trang mẫu chỉ có khi omega.dev=true");
		assertFalse(robot.lookup("#cash-status").query().isVisible(), "không bán hàng thì không cần trạng thái ca");

		robot.clickOn("#nav-BILLS");
		Fx.waitUntil("mở Quản lí đơn bán", () -> "BILLS".equals(shell().current()));
		Fx.waitUntil("màn hình Quản lí đơn bán", () -> robot.lookup("#bills-view").tryQuery().isPresent());
	}

	@Test
	void alreadyLoggedInAsksBeforeForcingLogin() {
		server.setAlreadyLoggedIn(true);
		login("NV0001", StubServer.PASSWORD);
		Fx.waitUntil("hỏi đăng nhập đè", () -> robot.lookup("Đăng nhập tại đây").tryQuery().isPresent());
		robot.clickOn("Đăng nhập tại đây");
		Fx.waitUntil("vào cửa sổ chính", () -> app.shell() != null);
		assertTrue(server.received("POST /api/auth/login"));
		assertTrue(server.requests().stream().anyMatch(r -> r.contains("\"force\":true")), server.requests().toString());
	}

	@Test
	void commandPaletteOpensScreenWithoutDiacritics() {
		loginAndWait();
		robot.press(KeyCode.CONTROL).press(KeyCode.K).release(KeyCode.K).release(KeyCode.CONTROL);
		Fx.waitUntil("mở bảng lệnh", () -> shell().palette().isOpen());
		robot.write("khach hang");
		Fx.waitUntil("lọc lệnh", () -> !shell().palette().shownCommands().isEmpty()
				&& shell().palette().shownCommands().get(0).title().equals("Khách hàng"));
		robot.type(KeyCode.ENTER);
		Fx.waitUntil("mở Khách hàng", () -> "CUSTOMERS".equals(shell().current()));
		assertFalse(Fx.call(() -> shell().palette().isOpen()));
		assertTrue(robot.lookup("#customers-view").tryQuery().isPresent(), "màn hình Khách hàng (FX2)");
		// Không có quyền thì không có lệnh
		assertTrue(Fx.call(() -> {
			shell().openPalette();
			shell().palette().input().setText("nhan vien");
			boolean none = shell().palette().shownCommands().stream()
					.noneMatch(c -> c.title().equals("Quản lí nhân viên"));
			shell().palette().close();
			return none;
		}));
	}

	@Test
	void themeTogglePersistsInPreferences() {
		loginAndWait();
		Node root = Fx.call(() -> app.stage().getScene().getRoot());
		robot.clickOn("#theme-toggle");
		Fx.waitUntil("chuyển sang tối", () -> Theme.mode() == ThemeMode.DARK);
		assertEquals("DARK", Theme.preferences().get("theme.mode", ""));
		assertTrue(Fx.call(() -> root.getPseudoClassStates().contains(Theme.DARK)));
		assertTrue(Fx.call(() -> root.getStyle().contains(Theme.colors().style(ThemeMode.DARK))));
		robot.clickOn("#theme-toggle");
		Fx.waitUntil("chuyển lại sáng", () -> Theme.mode() == ThemeMode.LIGHT);
		assertEquals("LIGHT", Theme.preferences().get("theme.mode", ""));
	}

	@Test
	void accessRefreshRebuildsMenuAndTellsUser() {
		loginAndWait();
		Fx.run(() -> shell().open("BILLS"));
		server.setAccess(StubServer.access(Permission.EMPLOYEE_VIEW));
		Fx.run(() -> app.refreshAccess());
		Fx.waitUntil("menu mới", () -> shell().sidebar().keys().contains("EMPLOYEES"));
		assertFalse(Fx.call(() -> shell().sidebar().keys().contains("BILLS")));
		assertEquals(Sidebar.HOME, Fx.call(() -> shell().current()), "màn hình hết quyền thì về Trang chủ");
		assertTrue(Fx.call(Toasts::visible).stream()
				.anyMatch(t -> t.contains("Quyền của bạn vừa được thay đổi, menu đã được cập nhật")));
	}

	@Test
	void expiredSessionReturnsToLoginWithWarning() {
		loginAndWait();
		server.setSessionExpired(true);
		Fx.run(() -> app.refreshAccess());
		Fx.waitUntil("về đăng nhập", () -> app.shell() == null && robot.lookup("#login").tryQuery().isPresent());
		assertFalse(ClientContext.isLoggedIn());
		Label warning = robot.lookup("#login-error").queryAs(Label.class);
		assertTrue(warning.isVisible());
		assertEquals(OmegaBookApp.SESSION_ENDED, warning.getText());
	}

	@Test
	void logoutFromUserMenuClosesSessionOnServer() {
		loginAndWait();
		robot.clickOn("#user-menu");
		robot.clickOn("Đăng xuất");
		Fx.waitUntil("về đăng nhập", () -> app.shell() == null);
		assertFalse(ClientContext.isLoggedIn());
		Fx.waitUntil("báo máy chủ", () -> server.received("POST /api/auth/logout"));
		assertTrue(server.requests().stream().filter(r -> r.startsWith("POST /api/auth/logout")).count() == 1);
		assertEquals("NV0001", robot.lookup("#login-employee").queryAs(javafx.scene.control.TextField.class).getText());
	}
}
