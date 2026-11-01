package com.omegabook.client.swing;

import com.omegabook.client.api.ApiException;

import raven.toast.Notifications;

/** Hiển thị thông báo lỗi thống nhất cho các màn hình. */
public final class Toasts {

	private Toasts() {
	}

	/**
	 * Báo lỗi cho người dùng. Lỗi hết phiên đăng nhập được bỏ qua vì ứng dụng đã
	 * tự chuyển về màn hình đăng nhập và thông báo riêng.
	 */
	public static void error(String prefix, Throwable error) {
		if (error instanceof ApiException api && api.isSessionExpired()) {
			return;
		}
		Notifications.getInstance().show(Notifications.Type.ERROR, 5000, (prefix == null ? "" : prefix) + message(error));
	}

	public static void success(String message) {
		Notifications.getInstance().show(Notifications.Type.SUCCESS, Notifications.Location.TOP_CENTER, message);
	}

	public static void info(String message) {
		Notifications.getInstance().show(Notifications.Type.INFO, Notifications.Location.TOP_CENTER, message);
	}

	public static void warning(String message) {
		Notifications.getInstance().show(Notifications.Type.WARNING, Notifications.Location.TOP_CENTER, message);
	}

	public static String message(Throwable error) {
		if (error instanceof ApiException api) {
			return api.getMessage();
		}
		return error.getMessage() == null ? error.getClass().getSimpleName() : error.getMessage();
	}
}
