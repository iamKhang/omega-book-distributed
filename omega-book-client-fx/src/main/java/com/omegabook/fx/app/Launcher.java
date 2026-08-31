package com.omegabook.fx.app;

import com.omegabook.client.api.ApiClient;

import javafx.application.Application;

/**
 * Điểm vào của jar chạy được ({@code java -jar omega-book-client-fx.jar}). Lớp chính không kế thừa
 * {@link Application} để JavaFX chạy được từ classpath (không cần module path).
 * <p>
 * Chạy qua trình cập nhật ({@code omega-book-launcher}) thì "Khởi động lại để cập nhật" thoát với mã
 * {@code ReleaseProtocol.UPDATE_EXIT_CODE} (75).
 * <p>
 * Tham số: {@code --gallery} mở thẳng trang "Mẫu giao diện" (kèm bật chế độ phát triển, không cần đăng nhập).
 */
public final class Launcher {

	private static volatile int exitCode;

	private Launcher() {
	}

	public static void main(String[] args) {
		ApiClient.setClientIdentity(ClientBuild.identity());
		Application.launch(OmegaBookApp.class, args);
		// Đóng để cập nhật: trình cập nhật (omega-book-launcher) nhận mã thoát này, tải bản mới rồi mở lại.
		if (exitCode != 0) {
			System.exit(exitCode);
		}
	}

	/** Mã thoát khi JavaFX đóng xong (ví dụ {@code ReleaseProtocol.UPDATE_EXIT_CODE}). */
	static void requestExit(int code) {
		exitCode = code;
	}
}
