package com.omegabook.server.common;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

import com.omegabook.common.error.ApiErrorCode;

/** Lỗi nghiệp vụ; được chuyển thành ProblemDetail với {@code code} tương ứng. */
public class ApiException extends RuntimeException {

	private static final long serialVersionUID = 1L;

	private final ApiErrorCode code;
	private final Map<String, Object> properties;

	public ApiException(ApiErrorCode code) {
		this(code, code.defaultMessage());
	}

	public ApiException(ApiErrorCode code, String message) {
		this(code, message, Map.of());
	}

	public ApiException(ApiErrorCode code, String message, Map<String, Object> properties) {
		super(message);
		this.code = code;
		this.properties = Collections.unmodifiableMap(new LinkedHashMap<>(properties));
	}

	public ApiErrorCode getCode() {
		return code;
	}

	/** Thuộc tính bổ sung đưa vào ProblemDetail (ví dụ productId, available). */
	public Map<String, Object> getProperties() {
		return properties;
	}
}
