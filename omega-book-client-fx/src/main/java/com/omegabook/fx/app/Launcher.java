package com.omegabook.fx.app;

import javafx.application.Application;

/**
 * Điểm vào của jar chạy được ({@code java -jar omega-book-client-fx.jar}). Lớp chính không kế thừa
 * {@link Application} để JavaFX chạy được từ classpath (không cần module path).
 * <p>
 * Tham số: {@code --gallery} mở thẳng trang "Mẫu giao diện" (kèm bật chế độ phát triển, không cần đăng nhập).
 */
public final class Launcher {

	private Launcher() {
	}

	public static void main(String[] args) {
		Application.launch(OmegaBookApp.class, args);
	}
}
