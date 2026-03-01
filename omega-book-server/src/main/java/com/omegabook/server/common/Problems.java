package com.omegabook.server.common;

import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;

import com.omegabook.common.error.ApiErrorCode;

/** Tạo ProblemDetail (RFC 9457) thống nhất cho toàn bộ API. */
public final class Problems {

	public static final String CODE = "code";

	private Problems() {
	}

	public static ProblemDetail of(ApiErrorCode code, String detail) {
		HttpStatus status = ErrorStatus.of(code);
		ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
		problem.setTitle(status.getReasonPhrase());
		problem.setProperty(CODE, code.name());
		return problem;
	}

	public static ProblemDetail of(ApiException ex) {
		ProblemDetail problem = of(ex.getCode(), ex.getMessage());
		ex.getProperties().forEach(problem::setProperty);
		return problem;
	}

	/** Dạng Map phẳng để ghi trực tiếp ra response (dùng trong bộ lọc bảo mật). */
	public static Map<String, Object> toMap(ProblemDetail problem) {
		Map<String, Object> body = new LinkedHashMap<>();
		body.put("type", problem.getType() == null ? "about:blank" : problem.getType().toString());
		body.put("title", problem.getTitle());
		body.put("status", problem.getStatus());
		body.put("detail", problem.getDetail());
		if (problem.getInstance() != null) {
			body.put("instance", problem.getInstance().toString());
		}
		if (problem.getProperties() != null) {
			body.putAll(problem.getProperties());
		}
		return body;
	}
}
