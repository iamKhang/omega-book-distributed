package com.omegabook.fx.app;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.testfx.api.FxRobot;
import org.testfx.api.FxToolkit;

import com.omegabook.client.session.ClientContext;
import com.omegabook.common.enums.Permission;
import com.omegabook.common.release.ReleasePlatform;
import com.omegabook.common.release.ReleaseProtocol;
import com.omegabook.fx.screens.inventory.StockUi;
import com.omegabook.fx.screens.login.LoginController;
import com.omegabook.fx.shell.Shell;
import com.omegabook.fx.testing.Fx;
import com.omegabook.fx.testing.StubServer;
import com.omegabook.fx.theme.Theme;
import com.omegabook.fx.update.UpdateBanner;
import com.omegabook.fx.update.UpdateRequiredPage;

/**
 * Cập nhật máy quầy trong ứng dụng thật (máy chủ giả): dải báo có bản mới, nút khởi động lại bị chặn khi đang bán dở,
 * trang bắt buộc cập nhật khi đăng nhập bị từ chối, mã thoát cho trình cập nhật.
 */
class UpdateFlowTest {

	private final FxRobot robot = new FxRobot();
	private final StockUi ui = new StockUi();
	private final List<Integer> exits = new CopyOnWriteArrayList<>();
	private final AtomicReference<String> blocker = new AtomicReference<>();
	private Runnable removeBlocker;
	private StubServer server;
	private OmegaBookApp app;

	@BeforeAll
	static void toolkit() {
		Fx.start();
	}

	@BeforeEach
	void prepare() throws Exception {
		System.setProperty("omega.client.version", "2.0.0");
		server = new StubServer().install();
		server.setAccess(StubServer.access(Permission.BILL_VIEW));
		Theme.preferences().remove(LoginController.REMEMBERED_ID);
		removeBlocker = Shell.addUpdateBlocker(blocker::get);
	}

	private void launch(boolean launcher) throws Exception {
		if (launcher) {
			System.setProperty(ReleaseProtocol.PROPERTY_LAUNCHER_VERSION, "1");
		} else {
			System.clearProperty(ReleaseProtocol.PROPERTY_LAUNCHER_VERSION);
		}
		app = (OmegaBookApp) FxToolkit.setupApplication(OmegaBookApp.class);
		Fx.run(() -> app.setExitHandler(exits::add));
	}

	@AfterEach
	void close() throws Exception {
		removeBlocker.run();
		if (app != null) {
			FxToolkit.cleanupApplication(app);
		}
		FxToolkit.cleanupStages();
		ClientContext.endSession();
		server.close();
		System.clearProperty("omega.client.version");
		System.clearProperty(ReleaseProtocol.PROPERTY_LAUNCHER_VERSION);
	}

	private void login() {
		robot.clickOn("#login-employee").eraseText(20).write("NV0001");
		robot.clickOn("#login-password").write(StubServer.PASSWORD);
		robot.clickOn("#login-submit");
	}

	private UpdateBanner banner() {
		return app.shell().updateBanner();
	}

	@Test
	void bannerWaitsUntilNothingIsInProgressThenExitsForTheLauncher() throws Exception {
		server.setLatestVersion("2.1.0");
		blocker.set("Đang thanh toán: hãy hoàn tất hoặc huỷ thanh toán trước");
		launch(true);
		login();
		Fx.waitUntil("vào cửa sổ chính", () -> app.shell() != null);
		Fx.waitUntil("dải báo bản mới", () -> Fx.call(() -> banner().isVisible()));
		assertTrue(Fx.call(() -> banner().messageLabel().getText()).contains("Có phiên bản mới 2.1.0"));
		String platform = ReleasePlatform.current().id();
		assertTrue(server.received("GET /api/client-updates/" + platform), server.requests().toString());
		assertTrue(server.clientHeaders().contains("fx/2.0.0/" + platform), server.clientHeaders().toString());

		// Đang thanh toán: nút tắt, có lí do.
		Fx.waitUntil("nút bị chặn", () -> Fx.call(() -> banner().restartButton().isDisabled()
				&& banner().reasonLabel().getText().contains("Đang thanh toán")));
		// Xong việc: nút bật lại (tự kiểm tra mỗi giây).
		blocker.set(null);
		Fx.waitUntil("nút bật", () -> Fx.call(() -> !banner().restartButton().isDisabled()));
		ui.click("#update-restart");
		Fx.waitUntil("hỏi xác nhận", () -> ui.dialogText("tải phiên bản 2.1.0"));
		ui.dialogButton("Khởi động lại");
		Fx.waitUntil("thoát với mã cập nhật", () -> exits.contains(ReleaseProtocol.UPDATE_EXIT_CODE));
	}

	@Test
	void withoutLauncherTheBannerExplainsManualUpdateAndDevBuildsSeeNothing() throws Exception {
		server.setLatestVersion("2.1.0");
		launch(false);
		login();
		Fx.waitUntil("vào cửa sổ chính", () -> app.shell() != null);
		Fx.waitUntil("dải báo bản mới", () -> Fx.call(() -> banner().isVisible()));
		assertTrue(Fx.call(() -> banner().messageLabel().getText()).contains("bộ cài đặt"));
		assertFalse(Fx.call(() -> banner().restartButton().isVisible()));
		ui.click("#update-later");
		Fx.waitUntil("ẩn dải báo", () -> Fx.call(() -> !banner().isVisible()));
		// Hỏi lại cùng bản: vẫn ẩn (đã bấm "Để sau").
		Fx.run(app::checkForUpdate);
		Fx.sleep(300);
		assertFalse(Fx.call(() -> banner().isVisible()));

		// Bản dev không bao giờ được báo.
		System.setProperty("omega.client.version", "dev");
		server.setLatestVersion("9.0.0");
		Fx.run(app::checkForUpdate);
		Fx.sleep(300);
		assertFalse(Fx.call(() -> banner().isVisible()));
	}

	@Test
	void loginBelowMinimumShowsUpdatePageAndUpdateNowExits() throws Exception {
		server.setUpdateRequired("2.1.0");
		launch(true);
		login();
		Fx.waitUntil("trang bắt buộc cập nhật", () -> Fx.call(() -> app.screen() instanceof UpdateRequiredPage));
		assertFalse(ClientContext.isLoggedIn());
		assertTrue(ui.text("#update-required-versions").contains("cần tối thiểu: 2.1.0"),
				ui.text("#update-required-versions"));
		assertTrue(ui.text("#update-required-message").contains("2.1.0"));
		ui.click("#update-now");
		Fx.waitUntil("thoát để cập nhật", () -> exits.equals(List.of(ReleaseProtocol.UPDATE_EXIT_CODE)));

		ui.click("#update-back");
		Fx.waitUntil("về đăng nhập", () -> robot.lookup("#login-submit").tryQuery().isPresent()
				&& !(Fx.call(() -> app.screen()) instanceof UpdateRequiredPage));
		assertEquals(1, exits.size());
	}

	@Test
	void withoutLauncherUpdateNowIsDisabledAndExplained() throws Exception {
		server.setUpdateRequired("2.1.0");
		launch(false);
		login();
		Fx.waitUntil("trang bắt buộc cập nhật", () -> Fx.call(() -> app.screen() instanceof UpdateRequiredPage));
		assertTrue(Fx.call(() -> ((UpdateRequiredPage) app.screen()).updateButton().isDisabled()));
		assertTrue(ui.text("#update-required-detail").contains("bộ cài đặt"));
	}
}
