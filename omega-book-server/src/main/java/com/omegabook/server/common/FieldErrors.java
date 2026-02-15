package com.omegabook.server.common;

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
}
