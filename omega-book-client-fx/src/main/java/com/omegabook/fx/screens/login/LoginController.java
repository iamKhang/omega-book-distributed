package com.omegabook.fx.screens.login;

import java.util.function.Consumer;

import com.omegabook.client.api.ApiException;
import com.omegabook.client.session.ClientContext;
import com.omegabook.common.dto.auth.LoginResponse;
import com.omegabook.common.error.ApiErrorCode;
import com.omegabook.fx.app.ClientBuild;
import com.omegabook.fx.app.Fxml;
import com.omegabook.fx.concurrent.Tasks;
import com.omegabook.fx.theme.Theme;
import com.omegabook.fx.ui.Dialogs;
import com.omegabook.fx.ui.Errors;
import com.omegabook.fx.ui.Icons;
import com.omegabook.fx.ui.Toasts;
import com.omegabook.fx.ui.Ui;

import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

/**
 * Đăng nhập và đổi mật khẩu. Nhớ mã nhân viên lần trước; lỗi hiện ngay trong biểu mẫu. Tài khoản đang đăng nhập ở
 * máy khác thì hỏi trước khi đăng nhập đè (như bản Swing).
 */
public final class LoginController {

	/** Khoá Preferences nhớ mã nhân viên đăng nhập lần trước. */
	public static final String REMEMBERED_ID = "login.employeeId";

	@FXML
	private HBox root;
	@FXML
	private VBox brand;
	@FXML
	private StackPane mark;
	@FXML
	private VBox features;
	@FXML
	private Label version;
	@FXML
	private VBox loginForm;
	@FXML
	private Label loginError;
	@FXML
	private TextField employeeId;
	@FXML
	private Label employeeIdError;
	@FXML
	private PasswordField password;
	@FXML
	private Label passwordError;
	@FXML
	private Button loginButton;
	@FXML
	private Label server;
	@FXML
	private VBox changeForm;
	@FXML
	private Label changeError;
	@FXML
	private TextField changeEmployeeId;
	@FXML
	private PasswordField oldPassword;
	@FXML
	private PasswordField newPassword;
	@FXML
	private PasswordField confirmPassword;
	@FXML
	private Button changeButton;

	private final Consumer<LoginResponse> onLoggedIn;
	private Consumer<ApiException> onUpdateRequired;
	private Parent view;

	private LoginController(Consumer<LoginResponse> onLoggedIn) {
		this.onLoggedIn = onLoggedIn;
	}

	/** Dựng màn hình; {@code onLoggedIn} chạy trên luồng JavaFX khi máy chủ đã xác thực. */
	public static LoginController create(Consumer<LoginResponse> onLoggedIn) {
		LoginController controller = new LoginController(onLoggedIn);
		controller.view = Fxml.load(LoginController.class, "/com/omegabook/fx/screens/login/login.fxml", controller);
		return controller;
	}

	/**
	 * Máy chủ từ chối vì máy quầy cũ hơn phiên bản tối thiểu ({@code CLIENT_UPDATE_REQUIRED}): chạy {@code action}
	 * thay vì báo lỗi trên biểu mẫu.
	 */
	public void setOnUpdateRequired(Consumer<ApiException> action) {
		this.onUpdateRequired = action;
	}

	public Parent view() {
		return view;
	}

	@FXML
	private void initialize() {
		mark.getChildren().add(Icons.of(Icons.BRAND));
		features.getChildren().addAll(feature(Icons.REGISTER, "Bán hàng nhanh, in hoá đơn ngay tại quầy"),
				feature(Icons.STORE, "Tồn kho, chuyển kho, kiểm kê theo từng cửa hàng"),
				feature(Icons.UP, "Báo cáo doanh thu, quỹ tiền mặt cho cả chuỗi"));
		version.setText("Giao diện mới · phiên bản " + ClientBuild.version());
		server.setText("Máy chủ: " + ClientContext.config().serverUrl());
		hideError(loginError);
		hideError(changeError);
		employeeIdError.setText("");
		passwordError.setText("");
		employeeId.setText(Theme.preferences().get(REMEMBERED_ID, ""));
		employeeId.textProperty().addListener((obs, old, text) -> clearLoginErrors());
		password.textProperty().addListener((obs, old, text) -> clearLoginErrors());
		// Chỉ nút của biểu mẫu đang hiện nhận phím Enter (hai nút mặc định cùng lúc thì Enter rơi vào nút đang ẩn).
		loginButton.defaultButtonProperty().bind(loginForm.visibleProperty());
		changeButton.defaultButtonProperty().bind(changeForm.visibleProperty());
		focusFirst();
	}

	private static HBox feature(org.kordamp.ikonli.Ikon icon, String text) {
		HBox row = new HBox(Icons.of(icon, 20), new Label(text));
		row.getStyleClass().add("ob-login-feature");
		return row;
	}

	/** Đặt con trỏ vào ô cần nhập (mã nhân viên, hoặc mật khẩu khi đã nhớ mã). */
	public void focusFirst() {
		Platform.runLater(() -> (employeeId.getText().isBlank() ? employeeId : password).requestFocus());
	}

	/** Về trạng thái ban đầu (sau khi đăng xuất): xoá mật khẩu, lỗi, quay lại chế độ đăng nhập. */
	public void reset() {
		password.clear();
		clearLoginErrors();
		showLogin();
	}

	/** Hiện một cảnh báo trên biểu mẫu đăng nhập (ví dụ hết phiên). */
	public void showWarning(String message) {
		showError(loginError, message);
	}

	@FXML
	private void onLogin() {
		String id = employeeId.getText().trim();
		String secret = password.getText();
		clearLoginErrors();
		if (id.isEmpty()) {
			employeeIdError.setText("Vui lòng nhập mã nhân viên");
			employeeId.requestFocus();
			return;
		}
		if (secret.isEmpty()) {
			passwordError.setText("Vui lòng nhập mật khẩu");
			password.requestFocus();
			return;
		}
		login(id, secret, false);
	}

	private void login(String id, String secret, boolean force) {
		loginButton.setText("Đang đăng nhập...");
		Tasks.call(() -> ClientContext.api().login(id, secret, force)).disable(loginForm).waitCursor(root)
				.onFinally(() -> loginButton.setText("Đăng nhập")).onSuccess(session -> {
					remember(id);
					password.clear();
					onLoggedIn.accept(session);
				}).onError(error -> {
					if (error instanceof ApiException api && api.is(ApiErrorCode.ALREADY_LOGGED_IN) && !force) {
						if (Dialogs.confirm(root, "Tài khoản đang được sử dụng",
								"Tài khoản đang đăng nhập ở thiết bị khác.",
								"Đăng nhập tại đây sẽ đăng xuất thiết bị đó.", "Đăng nhập tại đây")) {
							login(id, secret, true);
						}
						return;
					}
					if (error instanceof ApiException api && api.is(ApiErrorCode.CLIENT_UPDATE_REQUIRED)
							&& onUpdateRequired != null) {
						password.clear();
						onUpdateRequired.accept(api);
						return;
					}
					showError(loginError, message(error));
					password.selectAll();
					password.requestFocus();
				}).start();
	}

	private static String message(Throwable error) {
		Errors.Problem problem = Errors.describe(error);
		return problem.message() == null || problem.message().isBlank() ? problem.title()
				: problem.title() + ": " + problem.message();
	}

	private static void remember(String id) {
		try {
			Theme.preferences().put(REMEMBERED_ID, id);
			Theme.preferences().flush();
		} catch (Exception ignored) {
			// Không nhớ được mã nhân viên cũng không sao.
		}
	}

	@FXML
	private void showChangePassword() {
		changeEmployeeId.setText(employeeId.getText().trim());
		hideError(changeError);
		Ui.show(false, loginForm);
		Ui.show(true, changeForm);
		Platform.runLater(() -> (changeEmployeeId.getText().isBlank() ? changeEmployeeId : oldPassword).requestFocus());
	}

	@FXML
	private void showLogin() {
		Ui.show(false, changeForm);
		Ui.show(true, loginForm);
		focusFirst();
	}

	/** Kiểm tra biểu mẫu đổi mật khẩu như bản Swing; trả về câu báo lỗi hoặc {@code null}. */
	static String validateChange(String id, String current, String next, String confirm) {
		if (id.isEmpty()) {
			return "Mã đăng nhập không được bỏ trống!";
		}
		if (current.isEmpty()) {
			return "Mật khẩu không được bỏ trống!";
		}
		if (next.isEmpty()) {
			return "Mật khẩu mới không được bỏ trống!";
		}
		if (confirm.isEmpty()) {
			return "Bạn chưa xác nhận mật khẩu mới";
		}
		if (!next.equals(confirm)) {
			return "Mật khẩu xác nhận không trùng khớp!";
		}
		return null;
	}

	@FXML
	private void onChangePassword() {
		String id = changeEmployeeId.getText().trim();
		String current = oldPassword.getText();
		String next = newPassword.getText();
		String problem = validateChange(id, current, next, confirmPassword.getText());
		if (problem != null) {
			showError(changeError, problem);
			return;
		}
		hideError(changeError);
		Tasks.run(() -> ClientContext.api().changePassword(id, current, next)).disable(changeForm).onSuccess(ok -> {
			Toasts.success("Đổi mật khẩu thành công!");
			oldPassword.clear();
			newPassword.clear();
			confirmPassword.clear();
			employeeId.setText(id);
			password.clear();
			showLogin();
		}).onError(error -> showError(changeError, "Không thể đổi mật khẩu: " + message(error))).start();
	}

	private void clearLoginErrors() {
		hideError(loginError);
		employeeIdError.setText("");
		passwordError.setText("");
	}

	private static void showError(Label banner, String message) {
		banner.setText(message);
		Ui.show(true, banner);
	}

	private static void hideError(Label banner) {
		banner.setText("");
		Ui.show(false, banner);
	}
}
