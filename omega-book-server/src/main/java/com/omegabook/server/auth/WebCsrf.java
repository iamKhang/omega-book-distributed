package com.omegabook.server.auth;

import java.io.IOException;
import java.util.Set;
import java.util.function.Supplier;

import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.security.web.csrf.CsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfTokenRequestAttributeHandler;
import org.springframework.security.web.csrf.CsrfTokenRequestHandler;
import org.springframework.security.web.util.matcher.RequestMatcher;
import org.springframework.web.filter.OncePerRequestFilter;

import com.omegabook.common.api.ApiHeaders;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Chống CSRF cho bản web (token đôi, gần như {@code csrf().spa()} của Spring Security): máy chủ đặt cookie
 * {@value ApiHeaders#CSRF_COOKIE} (JavaScript đọc được, {@code Path=/}, {@code SameSite=Strict}); trang gửi lại giá
 * trị đó trong header {@value ApiHeaders#CSRF_HEADER} (Angular tự làm cho yêu cầu cùng nguồn). Trang khác không đọc
 * được cookie của mình nên không giả được header.
 * <p>
 * Bắt buộc với POST/PUT/PATCH/DELETE không có header {@code Authorization} mà là của bản web (header
 * {@code X-Omega-Client-App: web}) hoặc mang cookie phiên: gồm đăng nhập, đăng xuất, đổi mật khẩu, đăng kí máy quầy
 * từ trình duyệt. Không bắt buộc: yêu cầu có {@code Authorization: Bearer} (JavaFX, Swing: trang khác không đặt được
 * header này), cổng thanh toán gọi về ({@code /api/payment-webhooks/**}, kiểm chữ kí HMAC), GET/HEAD/OPTIONS/TRACE.
 */
final class WebCsrf {

	private static final Set<String> SAFE_METHODS = Set.of("GET", "HEAD", "OPTIONS", "TRACE");

	private WebCsrf() {
	}

	/**
	 * Cookie {@value ApiHeaders#CSRF_COOKIE}. Spring Security đổi token sau mỗi yêu cầu đã xác thực (xoá rồi đặt lại
	 * cookie); riêng yêu cầu nội dung ảnh sản phẩm bằng cookie phiên ({@link WebSessionTokenResolver#IMAGE_CONTENT},
	 * thẻ {@code <img>}) thì cookie được để nguyên: các thẻ ảnh tải song song với yêu cầu của trang, không đọc được
	 * {@code Set-Cookie} để gửi lại token, và không được làm mất / đổi token mà trang đang dùng.
	 */
	static CsrfTokenRepository repository(boolean secure) {
		CookieCsrfTokenRepository cookies = CookieCsrfTokenRepository.withHttpOnlyFalse();
		cookies.setCookieName(ApiHeaders.CSRF_COOKIE);
		cookies.setHeaderName(ApiHeaders.CSRF_HEADER);
		cookies.setCookiePath("/");
		cookies.setCookieCustomizer(cookie -> cookie.secure(secure).sameSite("Strict"));
		return new CsrfTokenRepository() {
			@Override
			public CsrfToken generateToken(HttpServletRequest request) {
				return cookies.generateToken(request);
			}

			@Override
			public void saveToken(CsrfToken token, HttpServletRequest request, HttpServletResponse response) {
				if (token == null && imageTag(request)) {
					return;
				}
				cookies.saveToken(token, request, response);
			}

			@Override
			public CsrfToken loadToken(HttpServletRequest request) {
				return cookies.loadToken(request);
			}
		};
	}

	/** {@code GET} nội dung ảnh sản phẩm không có {@code Authorization}: yêu cầu của thẻ {@code <img>} trên bản web. */
	private static boolean imageTag(HttpServletRequest request) {
		return !WebSessionCookies.hasAuthorizationHeader(request)
				&& WebSessionTokenResolver.IMAGE_CONTENT.matches(request);
	}

	/** Yêu cầu phải mang token CSRF đúng (cổng thanh toán được loại riêng trong SecurityConfig). */
	static final RequestMatcher REQUIRED = request -> !SAFE_METHODS.contains(request.getMethod())
			&& !WebSessionCookies.hasAuthorizationHeader(request)
			&& (WebSessionCookies.isWeb(request) || WebSessionCookies.sessionToken(request) != null);

	/**
	 * Như {@code csrf().spa()} nhưng chỉ cho bản web: yêu cầu của bản web (không có {@code Authorization}) luôn đọc token
	 * nên trình duyệt có cookie {@code XSRF-TOKEN} từ yêu cầu đầu tiên (đã có thì không đặt lại); JavaFX, Swing không
	 * nhận cookie nào. Token đọc từ header nguyên văn (giá trị cookie); không nhận token trong tham số form.
	 */
	static final class RequestHandler implements CsrfTokenRequestHandler {

		private final CsrfTokenRequestAttributeHandler plain = new CsrfTokenRequestAttributeHandler();

		@Override
		public void handle(HttpServletRequest request, HttpServletResponse response, Supplier<CsrfToken> token) {
			if (WebSessionCookies.isWeb(request) && !WebSessionCookies.hasAuthorizationHeader(request)) {
				plain.handle(request, response, token);
				token.get();
			}
		}

		@Override
		public String resolveCsrfTokenValue(HttpServletRequest request, CsrfToken token) {
			return request.getHeader(token.getHeaderName());
		}
	}

	/**
	 * Chỉ sau {@code CsrfFilter} mới cho đọc JWT trong cookie ({@link WebSessionTokenResolver}). Lí do: Spring Security
	 * bỏ kiểm CSRF cho mọi yêu cầu mà bộ đọc token tìm được token (vì coi là Bearer); nếu bộ đọc thấy cookie ngay lúc
	 * {@code CsrfFilter} chạy thì yêu cầu bằng cookie cũng thoát kiểm tra.
	 */
	static final class CookieAuthGate extends OncePerRequestFilter {

		@Override
		protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
				throws ServletException, IOException {
			request.setAttribute(WebSessionTokenResolver.CSRF_CHECKED, Boolean.TRUE);
			chain.doFilter(request, response);
		}
	}
}
