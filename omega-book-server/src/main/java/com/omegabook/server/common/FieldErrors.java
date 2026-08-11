package com.omegabook.server.common;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

import com.omegabook.common.error.ApiErrorCode;

/**
 * Lỗi dữ liệu đầu vào phát hiện ở tầng nghiệp vụ, trả về cùng dạng với lỗi Bean Validation: mã
 * {@code VALIDATION_FAILED} và {@code errors = {trường: thông báo}}.
 */
public final class FieldErrors {

	private FieldErrors() {
	}

	public static ApiException invalid(String field, String message) {
		return new ApiException(ApiErrorCode.VALIDATION_FAILED, message, Map.of("errors", Map.of(field, message)));
	}

	/**
	 * Nhiều trường sai cùng lúc; thông báo chính là lỗi đầu tiên.
	 *
	 * @param errors trường → thông báo, theo thứ tự hiển thị (không rỗng)
	 */
	public static ApiException invalid(Map<String, String> errors) {
		String first = errors.values().iterator().next();
		return new ApiException(ApiErrorCode.VALIDATION_FAILED, first,
				Map.of("errors", Collections.unmodifiableMap(new LinkedHashMap<>(errors))));
	}

	/** Lỗi theo trường trong một {@link ApiException} {@code VALIDATION_FAILED}, rỗng nếu không có. */
	@SuppressWarnings("unchecked")
	public static Map<String, String> of(ApiException exception) {
		Object errors = exception.getProperties().get("errors");
		return errors instanceof Map<?, ?> map ? (Map<String, String>) map : Map.of();
	}
}
