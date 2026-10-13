package com.omegabook.server.auth;

import java.time.Duration;

import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;

import com.omegabook.common.api.ApiHeaders;
import com.omegabook.common.api.ApiPaths;
import com.omegabook.server.config.OmegaProperties;
import com.omegabook.server.releases.ClientIdentity;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Cookie phiên đăng nhập của bản web.
 * <ul>
 * <li>{@value ApiHeaders#SESSION_COOKIE}: JWT, {@code HttpOnly}, {@code SameSite=Strict}, {@code Path=/api}, hạn như
 * token; JavaScript (và một lỗi XSS) không đọc được token.</li>
 * <li>{@value ApiHeaders#SIGNED_IN_COOKIE}: đọc được bằng JavaScript, {@code Path=/}, chỉ để trang biết có nên hỏi
 * lại phiên khi mở lại (không gọi {@code /api/auth/me} để nhận 401 khi chưa đăng nhập).</li>
 * </ul>
 * Máy chủ chỉ nhận cookie phiên ở yêu cầu của bản web (header {@code X-Omega-Client-App: web}) không có
 * {@code Authorization}: xem {@link WebSessionTokenResolver}.
 */
@Component
public class WebSessionCookies {

	private final boolean secure;
	private final Duration ttl;

	public WebSessionCookies(OmegaProperties properties) {
		this.secure = properties.security().web().cookieSecure();
		this.ttl = properties.security().jwt().ttl();
	}

	/** Yêu cầu từ bản web (header {@code X-Omega-Client-App: web}). */
	public static boolean isWeb(HttpServletRequest request) {
		return ClientIdentity.from(request).isWeb();
	}

	/** Yêu cầu có header {@code Authorization} (máy quầy JavaFX, Swing, công cụ gọi API). */
	public static boolean hasAuthorizationHeader(HttpServletRequest request) {
		return request.getHeader(HttpHeaders.AUTHORIZATION) != null;
	}

	/** Giá trị cookie phiên, {@code null} nếu không có hoặc rỗng. */
	public static String sessionToken(HttpServletRequest request) {
		Cookie[] cookies = request.getCookies();
		if (cookies == null) {
			return null;
		}
		for (Cookie cookie : cookies) {
			if (ApiHeaders.SESSION_COOKIE.equals(cookie.getName()) && cookie.getValue() != null
					&& !cookie.getValue().isBlank()) {
				return cookie.getValue();
			}
		}
		return null;
	}

	/** Đăng nhập web thành công: đặt hai cookie. */
	public void issue(HttpServletResponse response, String token) {
		response.addHeader(HttpHeaders.SET_COOKIE, session(token, ttl).toString());
		response.addHeader(HttpHeaders.SET_COOKIE, signedIn("1", ttl).toString());
	}

	/** Đăng xuất, phiên hết hạn hoặc bị đóng: xoá hai cookie (Max-Age=0). */
	public void clear(HttpServletResponse response) {
		response.addHeader(HttpHeaders.SET_COOKIE, session("", Duration.ZERO).toString());
		response.addHeader(HttpHeaders.SET_COOKIE, signedIn("", Duration.ZERO).toString());
	}

	public boolean secure() {
		return secure;
	}

	ResponseCookie session(String value, Duration maxAge) {
		return ResponseCookie.from(ApiHeaders.SESSION_COOKIE, value).httpOnly(true).secure(secure).sameSite("Strict")
				.path(ApiPaths.API).maxAge(maxAge).build();
	}

	ResponseCookie signedIn(String value, Duration maxAge) {
		return ResponseCookie.from(ApiHeaders.SIGNED_IN_COOKIE, value).httpOnly(false).secure(secure)
				.sameSite("Strict").path("/").maxAge(maxAge).build();
	}
}
