package com.omegabook.fx.app;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;
import java.util.logging.Logger;

import com.omegabook.client.config.ClientConfig;
import com.omegabook.client.session.ClientContext;
import com.omegabook.common.dto.auth.LoginResponse;
import com.omegabook.fx.concurrent.Tasks;
import com.omegabook.fx.screens.dev.GalleryPage;
import com.omegabook.fx.screens.login.LoginController;
import com.omegabook.fx.shell.Shell;
import com.omegabook.fx.theme.Theme;
import com.omegabook.fx.ui.Dialogs;
import com.omegabook.fx.ui.Overlays;
import com.omegabook.fx.ui.Toasts;

import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.image.Image;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;
import javafx.util.Duration;

/**
 * Ứng dụng JavaFX: đăng nhập ↔ cửa sổ chính, làm mới quyền định kì, hết phiên thì quay về đăng nhập, đăng xuất và
 * đóng ứng dụng như bản Swing.
 * <p>
 * Thuộc tính hệ thống: {@code omega.server.url} (địa chỉ máy chủ, xem {@link ClientConfig}), {@code omega.dev=true}
 * (hiện trang "Mẫu giao diện"), {@code omega.theme.file} (file màu thay cho {@code ~/.omegabook/theme.properties}).
 */
public class OmegaBookApp extends Application {

	private static final Logger LOGGER = Logger.getLogger(OmegaBookApp.class.getName());
	/** Như bản Swing: một phút hỏi lại quyền một lần. */
	static final int ACCESS_REFRESH_MILLIS = 60_000;
	public static final String DEV_PROPERTY = "omega.dev";
	static final String SESSION_ENDED = "Phiên đăng nhập đã kết thúc (hết hạn hoặc tài khoản vừa đăng nhập ở máy khác)."
			+ " Vui lòng đăng nhập lại.";

	private static OmegaBookApp current;

	private final StackPane holder = new StackPane();
	private Stage stage;
	private LoginController login;
	private Shell shell;
	private Timeline accessRefresh;
	private boolean dev;
	private boolean closing;

	/** Ứng dụng đang chạy (cho test). */
	public static OmegaBookApp current() {
		return current;
	}

	@Override
	public void start(Stage primaryStage) {
		current = this;
		stage = primaryStage;
		List<String> args = getParameters() == null ? List.of() : getParameters().getRaw();
		boolean gallery = args.contains("--gallery");
		dev = gallery || Boolean.getBoolean(DEV_PROPERTY);

		if (!initialized()) {
			ClientContext.init(ClientConfig.load());
		}
		Theme.install();
		ClientContext.api().client().setSessionExpiredListener(() -> Platform.runLater(this::onSessionExpired));

		login = LoginController.create(this::onLoggedIn);
		holder.setId("screen");
		Scene scene = new Scene(Overlays.wrap(holder), 1366, 800);
		Theme.apply(scene);
		stage.setScene(scene);
		stage.setTitle("Omega Book");
		stage.setMinWidth(1024);
		stage.setMinHeight(680);
		var icon = OmegaBookApp.class.getResource("/com/omegabook/fx/images/icon.png");
		if (icon != null) {
			stage.getIcons().add(new Image(icon.toExternalForm()));
		}
		stage.setOnCloseRequest(event -> {
			event.consume();
			requestClose();
		});

		accessRefresh = new Timeline(new KeyFrame(Duration.millis(ACCESS_REFRESH_MILLIS), e -> refreshAccess()));
		accessRefresh.setCycleCount(Timeline.INDEFINITE);

		if (gallery) {
			holder.getChildren().setAll(new GalleryPage());
		} else {
			showLogin();
		}
		stage.show();
	}

	private static boolean initialized() {
		try {
			ClientContext.api();
			return true;
		} catch (NullPointerException e) {
			return false;
		}
	}

	// ---------------------------------------------------------------- đăng nhập / đăng xuất

	private void onLoggedIn(LoginResponse session) {
		ClientContext.startSession(session);
		disposeShell();
		Overlays.hide();
		shell = new Shell(this::logout, dev);
		holder.getChildren().setAll(shell);
		accessRefresh.playFromStart();
		Toasts.success("Đăng nhập vào hệ thống thành công");
	}

	/** Đăng xuất: lấy token trước, về màn hình đăng nhập ngay, báo máy chủ đóng ca ở nền. */
	public void logout() {
		String token = ClientContext.api().client().accessToken();
		showLogin();
		Tasks.run(() -> ClientContext.api().logout(token))
				.onSuccess(ok -> Toasts.info("Đăng xuất khỏi hệ thống thành công")).onError(error -> {
					LOGGER.log(Level.WARNING, "Không đóng được ca làm việc trên server", error);
					Toasts.warning("Đã đăng xuất, nhưng không báo được cho máy chủ: " + Toasts.message(error));
				}).start();
	}

	private void onSessionExpired() {
		if (!ClientContext.isLoggedIn()) {
			return;
		}
		showLogin();
		// Báo ngay trên biểu mẫu đăng nhập (không chặn bằng hộp thoại: có thể đang có hộp thoại khác mở).
		login.showWarning(SESSION_ENDED);
		Toasts.warning("Hết phiên đăng nhập");
	}

	private void showLogin() {
		if (accessRefresh != null) {
			accessRefresh.stop();
		}
		ClientContext.endSession();
		disposeShell();
		Overlays.hide();
		login.reset();
		holder.getChildren().setAll(login.view());
		login.focusFirst();
	}

	private void disposeShell() {
		if (shell != null) {
			shell.dispose();
			shell = null;
		}
	}

	/** Hỏi lại quyền (như bản Swing): quyền khác thì cập nhật menu và báo cho người dùng. */
	void refreshAccess() {
		if (!ClientContext.isLoggedIn()) {
			accessRefresh.stop();
			return;
		}
		Tasks.call(() -> ClientContext.api().me()).onSuccess(session -> {
			if (ClientContext.isLoggedIn() && shell != null && session.access() != null
					&& !session.access().equals(ClientContext.access())) {
				ClientContext.updateAccess(session.access());
				shell.refreshAccess();
				Toasts.info("Quyền của bạn vừa được thay đổi, menu đã được cập nhật");
			}
		}).onError(error -> LOGGER.log(Level.FINE, "Không cập nhật được quyền", error)).start();
	}

	// ---------------------------------------------------------------- đóng ứng dụng

	private void requestClose() {
		if (closing) {
			return;
		}
		if (Dialogs.confirm(holder, "Đóng ứng dụng?", "Bạn có thật sự muốn tắt OmegaBook?", null, "Tắt")) {
			closing = true;
			Platform.exit();
		}
	}

	/** Đang đăng nhập thì cố đóng ca trên server (tối đa 3 giây), như bản Swing. */
	@Override
	public void stop() {
		if (accessRefresh != null) {
			accessRefresh.stop();
		}
		if (ClientContext.isLoggedIn()) {
			try {
				CompletableFuture.runAsync(() -> ClientContext.api().logout()).get(3, TimeUnit.SECONDS);
			} catch (Exception e) {
				LOGGER.log(Level.WARNING, "Không đóng được ca làm việc khi thoát", e);
			}
		}
		current = null;
	}

	// ---------------------------------------------------------------- cho test

	public Stage stage() {
		return stage;
	}

	public Shell shell() {
		return shell;
	}

	public LoginController loginController() {
		return login;
	}

	public Node screen() {
		return holder.getChildren().isEmpty() ? null : holder.getChildren().get(0);
	}

	public boolean isDev() {
		return dev;
	}
}
