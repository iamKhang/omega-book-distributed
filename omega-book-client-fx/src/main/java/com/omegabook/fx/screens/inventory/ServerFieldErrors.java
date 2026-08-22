package com.omegabook.fx.screens.inventory;

import java.util.LinkedHashMap;
import java.util.Map;

import com.omegabook.client.api.ApiException;
import com.omegabook.common.error.ApiErrorCode;
import com.omegabook.fx.ui.Errors;
import com.omegabook.fx.view.Form;

import javafx.application.Platform;
import javafx.scene.control.Control;

/**
 * Đưa lỗi của server về đúng ô trên biểu mẫu: lỗi {@code VALIDATION_FAILED} theo từng trường ({@code errors.isbn},
 * {@code errors.barcode}...) và các mã lỗi gắn với một ô (ví dụ trùng số điện thoại). Lỗi không gắn với ô nào vẫn
 * hiện ở đầu hộp thoại như bình thường.
 */
public final class ServerFieldErrors {

	private record Target(Form form, Control control) {
	}

	private final Map<String, Target> fields = new LinkedHashMap<>();
	private final Map<ApiErrorCode, String> codes = new LinkedHashMap<>();

	/** Lỗi của trường {@code key} (tên trường trong yêu cầu gửi lên, ví dụ {@code isbn}, {@code book.author}). */
	public ServerFieldErrors field(String key, Form form, Control control) {
		fields.put(key, new Target(form, control));
		return this;
	}

	/** Mã lỗi {@code code} là lỗi của trường {@code key} (thông báo của server hiện dưới ô đó). */
	public ServerFieldErrors code(ApiErrorCode code, String key) {
		codes.put(code, key);
		return this;
	}

	/**
	 * Lời nhắn cho từng ô (khoá: tên trường đã đăng ký) của một lỗi, rỗng nếu không gắn với ô nào. Không phụ thuộc
	 * luồng.
	 */
	public Map<String, String> messages(Throwable error) {
		Map<String, String> result = new LinkedHashMap<>();
		if (!(Errors.unwrap(error) instanceof ApiException api)) {
			return result;
		}
		String byCode = api.code() == null ? null : codes.get(api.code());
		if (byCode != null && fields.containsKey(byCode)) {
			result.put(byCode, api.getMessage());
		}
		if (api.is(ApiErrorCode.VALIDATION_FAILED) && api.error() != null && api.error().errors() != null) {
			api.error().errors().forEach((key, message) -> {
				if (fields.containsKey(key)) {
					result.putIfAbsent(key, message);
				}
			});
		}
		return result;
	}

	/** Đánh dấu các ô sai (trên luồng JavaFX). {@code true} nếu có ít nhất một ô. */
	public boolean apply(Throwable error) {
		Map<String, String> messages = messages(error);
		messages.forEach((key, message) -> {
			Target target = fields.get(key);
			target.form().invalid(target.control(), message);
		});
		return !messages.isEmpty();
	}

	/**
	 * Gọi trong việc nền gửi lên server: lỗi gắn với ô thì đánh dấu ô (chuyển sang luồng JavaFX) rồi ném tiếp để hộp
	 * thoại vẫn mở và báo lỗi.
	 */
	public RuntimeException mark(RuntimeException error) {
		if (!messages(error).isEmpty()) {
			Platform.runLater(() -> apply(error));
		}
		return error;
	}
}
