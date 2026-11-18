package com.omegabook.server.auth;

import org.springframework.http.HttpMethod;
import org.springframework.security.oauth2.server.resource.web.BearerTokenResolver;
import org.springframework.security.oauth2.server.resource.web.DefaultBearerTokenResolver;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.security.web.util.matcher.OrRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;

import com.omegabook.common.api.ApiPaths;

import jakarta.servlet.http.HttpServletRequest;

/**
 * Nguồn của JWT trong một yêu cầu:
 * <ol>
 * <li>có header {@code Authorization}: chỉ dùng header ({@code Bearer ...}, sai dạng là 401), cookie bị bỏ qua. Đây là
 * cách của JavaFX, Swing, công cụ gọi API; không cần token CSRF;</li>
 * <li>không có header {@code Authorization}, yêu cầu của bản web ({@code X-Omega-Client-App: web}): token trong
 * cookie {@code OMEGA_SESSION}; yêu cầu đổi dữ liệu phải kèm token CSRF ({@link WebCsrf});</li>
 * <li>không có header {@code Authorization}, {@code GET} nội dung ảnh sản phẩm ({@link #IMAGE_CONTENT}): token trong
 * cookie {@code OMEGA_SESSION} dù không có {@code X-Omega-Client-App}. Bản web đặt các địa chỉ này thẳng vào
 * {@code <img src>} (thẻ ảnh không gửi được header riêng), để khi ảnh nằm trên S3 trình duyệt theo lời chuyển hướng
 * {@code 302} mà không cần CORS. Cookie là {@code SameSite=Strict} nên trang khác nhúng địa chỉ này không kèm được
 * cookie; yêu cầu chỉ đọc, chỉ trả ảnh;</li>
 * <li>còn lại: không có token (cookie phiên gửi kèm yêu cầu không phải của bản web, hay gửi tới đăng nhập, đổi mật
 * khẩu, {@code /api/auth/csrf}, bị bỏ qua).</li>
 * </ol>
 * Không đọc token từ tham số URL.
 */
final class WebSessionTokenResolver implements BearerTokenResolver {

	/** Đăng nhập, đổi mật khẩu, lấy cookie CSRF không cần phiên: cookie phiên cũ (đã hết hạn) không được làm hỏng. */
	private static final RequestMatcher PUBLIC_AUTH = new OrRequestMatcher(
			PathPatternRequestMatcher.pathPattern(HttpMethod.POST, ApiPaths.AUTH_LOGIN),
			PathPatternRequestMatcher.pathPattern(HttpMethod.POST, ApiPaths.AUTH_CHANGE_PASSWORD),
			PathPatternRequestMatcher.pathPattern(HttpMethod.GET, ApiPaths.AUTH_CSRF));

	/** {@code GET} nội dung ảnh chính, nội dung một ảnh của sản phẩm (không gồm danh sách ảnh, là JSON). */
	static final RequestMatcher IMAGE_CONTENT = new OrRequestMatcher(
			PathPatternRequestMatcher.pathPattern(HttpMethod.GET, ApiPaths.PRODUCTS + "/{productId}" + ApiPaths.IMAGE),
			PathPatternRequestMatcher.pathPattern(HttpMethod.GET,
					ApiPaths.PRODUCTS + "/{productId}" + ApiPaths.IMAGES + "/{imageId}"));

	/** Thuộc tính yêu cầu do {@link WebCsrf.CookieAuthGate} đặt sau khi {@code CsrfFilter} đã kiểm. */
	static final String CSRF_CHECKED = WebSessionTokenResolver.class.getName() + ".CSRF_CHECKED";

	private final DefaultBearerTokenResolver header = new DefaultBearerTokenResolver();

	@Override
	public String resolve(HttpServletRequest request) {
		if (WebSessionCookies.hasAuthorizationHeader(request)) {
			return header.resolve(request);
		}
		if (request.getAttribute(CSRF_CHECKED) != null && !PUBLIC_AUTH.matches(request)
				&& (WebSessionCookies.isWeb(request) || IMAGE_CONTENT.matches(request))) {
			return WebSessionCookies.sessionToken(request);
		}
		return null;
	}
}
