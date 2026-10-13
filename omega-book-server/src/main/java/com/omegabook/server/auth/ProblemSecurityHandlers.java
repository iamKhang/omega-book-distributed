package com.omegabook.server.auth;

import java.io.IOException;

import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.security.web.csrf.CsrfException;

import com.omegabook.common.error.ApiErrorCode;
import com.omegabook.server.common.Problems;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import tools.jackson.databind.json.JsonMapper;

/** Trả lỗi 401/403 của tầng bảo mật dưới dạng ProblemDetail giống phần còn lại của API. */
class ProblemSecurityHandlers implements AuthenticationEntryPoint, AccessDeniedHandler {

	private final JsonMapper jsonMapper;
	private final WebSessionCookies webCookies;

	ProblemSecurityHandlers(JsonMapper jsonMapper, WebSessionCookies webCookies) {
		this.jsonMapper = jsonMapper;
		this.webCookies = webCookies;
	}

	@Override
	public void commence(HttpServletRequest request, HttpServletResponse response,
			AuthenticationException authException) throws IOException {
		response.setHeader("WWW-Authenticate", "Bearer");
		// Cookie phiên (đã dùng để xác thực) hết hạn, bị đăng xuất từ xa hoặc bị đá: xoá để trang web về đăng nhập và lần
		// sau không hỏi lại. Yêu cầu không phải của bản web (cookie bị bỏ qua) không xoá cookie còn tốt.
		if (WebSessionCookies.isWeb(request) && !WebSessionCookies.hasAuthorizationHeader(request)
				&& WebSessionCookies.sessionToken(request) != null) {
			webCookies.clear(response);
		}
		write(response, Problems.of(ApiErrorCode.UNAUTHENTICATED, ApiErrorCode.UNAUTHENTICATED.defaultMessage()));
	}

	@Override
	public void handle(HttpServletRequest request, HttpServletResponse response,
			AccessDeniedException accessDeniedException) throws IOException {
		ApiErrorCode code = accessDeniedException instanceof CsrfException ? ApiErrorCode.CSRF_TOKEN_INVALID
				: ApiErrorCode.ACCESS_DENIED;
		write(response, Problems.of(code, code.defaultMessage()));
	}

	private void write(HttpServletResponse response, ProblemDetail problem) throws IOException {
		response.setStatus(problem.getStatus());
		response.setCharacterEncoding("UTF-8");
		response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
		jsonMapper.writeValue(response.getOutputStream(), Problems.toMap(problem));
	}
}
