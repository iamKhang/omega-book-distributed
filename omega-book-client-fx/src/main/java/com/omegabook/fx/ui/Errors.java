package com.omegabook.fx.ui;

import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutionException;

import com.omegabook.client.api.ApiException;

/** Diễn giải lỗi để báo cho người dùng: tiêu đề, lời nhắn tiếng Việt và chi tiết kỹ thuật (mã lỗi, HTTP). */
public final class Errors {

	/** @param detail dòng chữ nhỏ dưới lời nhắn, {@code null} nếu không có */
	public record Problem(String title, String message, String detail) {
	}

	private Errors() {
	}

	public static Problem describe(Throwable error) {
		Throwable cause = unwrap(error);
		if (cause instanceof ApiException api) {
			if (api.isConnectionError()) {
				return new Problem("Không kết nối được máy chủ", api.getMessage(),
						"Kiểm tra mạng hoặc địa chỉ máy chủ, rồi thử lại.");
			}
			if (api.isSessionExpired()) {
				return new Problem("Hết phiên đăng nhập", api.getMessage(), null);
			}
			String detail = api.code() == null ? "HTTP " + api.status()
					: "Mã lỗi: " + api.code().name() + " (HTTP " + api.status() + ")";
			return new Problem(api.status() == 403 ? "Không có quyền" : "Không thực hiện được", api.getMessage(),
					detail);
		}
		String message = cause.getMessage() == null || cause.getMessage().isBlank() ? cause.getClass().getSimpleName()
				: cause.getMessage();
		return new Problem("Đã có lỗi", message, cause.getClass().getSimpleName());
	}

	/** Bỏ các lớp bọc ({@link ExecutionException}, {@link CompletionException}) để lấy lỗi gốc. */
	public static Throwable unwrap(Throwable error) {
		Throwable current = error;
		while ((current instanceof ExecutionException || current instanceof CompletionException)
				&& current.getCause() != null) {
			current = current.getCause();
		}
		return current;
	}
}
