package com.omegabook.server.auth;

import java.util.Map;

import javax.crypto.SecretKey;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.DelegatingPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.csrf.CsrfFilter;
import org.springframework.security.web.header.writers.DelegatingRequestMatcherHeaderWriter;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter.ReferrerPolicy;
import org.springframework.security.web.header.writers.StaticHeadersWriter;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;

import com.nimbusds.jose.jwk.source.ImmutableSecret;
import com.omegabook.common.api.ApiPaths;
import com.omegabook.server.config.OmegaProperties;
import com.omegabook.server.repository.ShiftRepository;

import tools.jackson.databind.json.JsonMapper;

/**
 * Bảo mật API: không trạng thái (stateless), xác thực bằng JWT ký HMAC. JavaFX, Swing gửi token bằng
 * {@code Authorization: Bearer}; bản web nhận token trong cookie HttpOnly ({@link WebSessionCookies}) và gửi kèm token
 * chống CSRF ({@link WebCsrf}).
 * Phân quyền được kiểm tra ở SERVER (hệ thống cũ chỉ ẩn menu ở client).
 */
@Configuration(proxyBeanMethods = false)
@EnableWebSecurity
public class SecurityConfig {

	@Bean
	SecurityFilterChain apiSecurity(HttpSecurity http, JsonMapper jsonMapper, WebSessionCookies webCookies)
			throws Exception {
		ProblemSecurityHandlers handlers = new ProblemSecurityHandlers(jsonMapper, webCookies);
		// Bản web xác thực bằng cookie nên cần chống CSRF (token đôi); yêu cầu có Authorization: Bearer (JavaFX, Swing)
		// và cổng thanh toán gọi về thì không: xem WebCsrf.
		http.csrf(csrf -> csrf.csrfTokenRepository(WebCsrf.repository(webCookies.secure()))
				.csrfTokenRequestHandler(new WebCsrf.RequestHandler())
				.requireCsrfProtectionMatcher(WebCsrf.REQUIRED)
				.ignoringRequestMatchers(PathPatternRequestMatcher.pathPattern(ApiPaths.PAYMENT_WEBHOOKS + "/**")))
				.addFilterAfter(new WebCsrf.CookieAuthGate(), CsrfFilter.class)
				.sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
				.authorizeHttpRequests(auth -> auth
						.requestMatchers(HttpMethod.POST, ApiPaths.AUTH_LOGIN, ApiPaths.AUTH_CHANGE_PASSWORD).permitAll()
						// Bản web lấy cookie chống CSRF trước khi đăng nhập (không trả gì khác).
						.requestMatchers(HttpMethod.GET, ApiPaths.AUTH_CSRF).permitAll()
						// Trình cập nhật máy quầy hỏi bản mới, tải file trước khi đăng nhập (file đã ký, chỉ bản phát hành).
						.requestMatchers(HttpMethod.GET, ApiPaths.CLIENT_UPDATES + "/**").permitAll()
						.requestMatchers(HttpMethod.HEAD, ApiPaths.CLIENT_UPDATES + "/**").permitAll()
						.requestMatchers("/actuator/health", "/actuator/info", "/error").permitAll()
						// Cổng thanh toán gọi về (không có token): server kiểm tra chữ kí HMAC của từng lời gọi, không tin
						// gì khác. Trang đưa khách về sau khi trả là trang tĩnh, không đổi trạng thái gì.
						.requestMatchers(HttpMethod.POST, ApiPaths.PAYMENT_WEBHOOK_PAYOS, ApiPaths.PAYMENT_WEBHOOK_MOMO)
						.permitAll()
						.requestMatchers(HttpMethod.GET, ApiPaths.PAYMENT_RETURN).permitAll()
						// Mô tả OpenAPI, Swagger UI: chỉ có khi bật springdoc.api-docs.enabled / swagger-ui.enabled
						// (mặc định tắt); tắt thì các đường dẫn này trả 404.
						.requestMatchers(HttpMethod.GET, "/v3/api-docs", "/v3/api-docs/**", "/swagger-ui.html",
								"/swagger-ui/**")
						.permitAll()
						// Quyền chi tiết khai báo trên từng endpoint (@RequiresPermission), kiểm tra ở
						// PermissionInterceptor; ở đây chỉ yêu cầu đăng nhập.
						.anyRequest().authenticated())
				.oauth2ResourceServer(oauth -> oauth
						.bearerTokenResolver(new WebSessionTokenResolver())
						.jwt(Customizer.withDefaults())
						.authenticationEntryPoint(handlers)
						.accessDeniedHandler(handlers))
				.exceptionHandling(ex -> ex.authenticationEntryPoint(handlers).accessDeniedHandler(handlers))
				// Mặc định của Spring Security (nosniff, X-Frame-Options DENY, Cache-Control no-store, HSTS khi https)
				// cộng thêm: không gửi Referer; API chỉ trả JSON/file nên CSP chặn hết (không ảnh hưởng Swagger UI).
				// Trang web (nginx) có CSP riêng: omega-book-web/nginx/omega-book.conf.
				.headers(headers -> headers
						.referrerPolicy(referrer -> referrer.policy(ReferrerPolicy.NO_REFERRER))
						.addHeaderWriter(new DelegatingRequestMatcherHeaderWriter(
								PathPatternRequestMatcher.pathPattern(ApiPaths.API + "/**"),
								new StaticHeadersWriter("Content-Security-Policy",
										"default-src 'none'; frame-ancestors 'none'; sandbox"))));
		return http.build();
	}

	/** Mật khẩu mới băm bằng BCrypt; mật khẩu MD5 cũ (không tiền tố) vẫn đăng nhập được. */
	@Bean
	PasswordEncoder passwordEncoder() {
		DelegatingPasswordEncoder encoder = new DelegatingPasswordEncoder("bcrypt",
				Map.of("bcrypt", new BCryptPasswordEncoder(), "MD5", new LegacyMd5PasswordEncoder()));
		encoder.setDefaultPasswordEncoderForMatches(new LegacyMd5PasswordEncoder());
		return encoder;
	}

	@Bean
	SecretKey jwtSigningKey(OmegaProperties properties) {
		return JwtSecret.from(properties.security().jwt().secret());
	}

	@Bean
	JwtEncoder jwtEncoder(SecretKey jwtSigningKey) {
		return new NimbusJwtEncoder(new ImmutableSecret<>(jwtSigningKey));
	}

	@Bean
	JwtDecoder jwtDecoder(SecretKey jwtSigningKey, OmegaProperties properties, ShiftRepository shiftRepository) {
		NimbusJwtDecoder decoder = NimbusJwtDecoder.withSecretKey(jwtSigningKey).macAlgorithm(MacAlgorithm.HS256)
				.build();
		decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(
				JwtValidators.createDefaultWithIssuer(properties.security().jwt().issuer()),
				new OpenShiftTokenValidator(shiftRepository)));
		return decoder;
	}
}
