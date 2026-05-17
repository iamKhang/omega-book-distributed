package com.omegabook.server.auth;

import java.util.Arrays;
import java.util.Map;

import javax.crypto.SecretKey;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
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
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.security.web.SecurityFilterChain;

import com.nimbusds.jose.jwk.source.ImmutableSecret;
import com.omegabook.common.api.ApiPaths;
import com.omegabook.common.enums.EmployeeRole;
import com.omegabook.server.config.OmegaProperties;
import com.omegabook.server.repository.ShiftRepository;

import tools.jackson.databind.json.JsonMapper;

/**
 * Bảo mật API: không trạng thái (stateless), xác thực bằng JWT ký HMAC.
 * Phân quyền được kiểm tra ở SERVER (hệ thống cũ chỉ ẩn menu ở client).
 */
@Configuration(proxyBeanMethods = false)
@EnableWebSecurity
public class SecurityConfig {

	/** Vai trò được bán hàng và thay đổi dữ liệu (mọi vai trò trừ kế toán). */
	private static final String[] SELLER_ROLES = Arrays.stream(EmployeeRole.values())
			.filter(EmployeeRole::canSell).map(EmployeeRole::name).toArray(String[]::new);

	@Bean
	SecurityFilterChain apiSecurity(HttpSecurity http, JsonMapper jsonMapper) throws Exception {
		ProblemSecurityHandlers handlers = new ProblemSecurityHandlers(jsonMapper);
		http.csrf(csrf -> csrf.disable())
				.sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
				.authorizeHttpRequests(auth -> auth
						.requestMatchers(HttpMethod.POST, ApiPaths.AUTH_LOGIN, ApiPaths.AUTH_CHANGE_PASSWORD).permitAll()
						.requestMatchers("/actuator/health", "/actuator/info", "/error").permitAll()
						// Hoàn tiền cho khách (chuyển khoản) là việc của kế toán.
						.requestMatchers(ApiPaths.REFUNDS, ApiPaths.REFUNDS + "/**").hasRole(EmployeeRole.ACCOUNTANT.name())
						.requestMatchers(HttpMethod.POST, ApiPaths.AUTH_LOGOUT).authenticated()
						// Như menu hệ thống cũ: nhân viên bán hàng được xem nhưng không được thêm/sửa nhà cung cấp.
						.requestMatchers(HttpMethod.POST, ApiPaths.SUPPLIERS).hasRole(EmployeeRole.STORE_MANAGER.name())
						.requestMatchers(HttpMethod.PUT, ApiPaths.SUPPLIERS + "/**").hasRole(EmployeeRole.STORE_MANAGER.name())
						// Công nợ nhà cung cấp: cửa hàng trưởng xem, kế toán xem và ghi nhận thanh toán.
						.requestMatchers(HttpMethod.GET, ApiPaths.PAYABLES, ApiPaths.PAYABLES + "/**")
								.hasAnyRole(EmployeeRole.STORE_MANAGER.name(), EmployeeRole.ACCOUNTANT.name())
						.requestMatchers(ApiPaths.PAYABLES, ApiPaths.PAYABLES + "/**").hasRole(EmployeeRole.ACCOUNTANT.name())
						// Quyết định nhập/xuất của cửa hàng: đặt hàng, trả nhà cung cấp, xuất huỷ, chuyển kho, kiểm kê,
						// tồn tối thiểu. Nhân viên bán hàng chỉ nhận hàng (phiếu nhập, nhận chuyển kho) và nhập số đếm.
						.requestMatchers(HttpMethod.GET, ApiPaths.PURCHASE_ORDER_SUGGESTIONS).hasRole(EmployeeRole.STORE_MANAGER.name())
						.requestMatchers(HttpMethod.POST, ApiPaths.PURCHASE_ORDERS, ApiPaths.PURCHASE_ORDERS + "/**")
								.hasRole(EmployeeRole.STORE_MANAGER.name())
						.requestMatchers(HttpMethod.PUT, ApiPaths.PURCHASE_ORDERS + "/**").hasRole(EmployeeRole.STORE_MANAGER.name())
						.requestMatchers(HttpMethod.POST, ApiPaths.SUPPLIER_RETURNS, ApiPaths.WRITE_OFFS, ApiPaths.TRANSFERS,
								ApiPaths.TRANSFERS + "/*" + ApiPaths.CANCEL, ApiPaths.STOCKTAKES,
								ApiPaths.STOCKTAKES + "/*" + ApiPaths.BALANCE, ApiPaths.STOCKTAKES + "/*" + ApiPaths.CANCEL)
								.hasRole(EmployeeRole.STORE_MANAGER.name())
						.requestMatchers(HttpMethod.PUT, ApiPaths.STOCK_LEVELS + "/**").hasRole(EmployeeRole.STORE_MANAGER.name())
						// Kế toán chỉ xem: bán hàng, lập/xác nhận đổi trả, sửa danh mục là của quản lí và nhân viên bán hàng.
						.requestMatchers(HttpMethod.POST, ApiPaths.API + "/**").hasAnyRole(SELLER_ROLES)
						.requestMatchers(HttpMethod.PUT, ApiPaths.API + "/**").hasAnyRole(SELLER_ROLES)
						.requestMatchers(HttpMethod.PATCH, ApiPaths.API + "/**").hasAnyRole(SELLER_ROLES)
						.requestMatchers(HttpMethod.DELETE, ApiPaths.API + "/**").hasAnyRole(SELLER_ROLES)
						.anyRequest().authenticated())
				.oauth2ResourceServer(oauth -> oauth
						.jwt(jwt -> jwt.jwtAuthenticationConverter(jwtAuthenticationConverter()))
						.authenticationEntryPoint(handlers)
						.accessDeniedHandler(handlers))
				.exceptionHandling(ex -> ex.authenticationEntryPoint(handlers).accessDeniedHandler(handlers));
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

	private static JwtAuthenticationConverter jwtAuthenticationConverter() {
		JwtGrantedAuthoritiesConverter authorities = new JwtGrantedAuthoritiesConverter();
		authorities.setAuthoritiesClaimName(CurrentEmployee.CLAIM_ROLE);
		authorities.setAuthorityPrefix("ROLE_");
		JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
		converter.setJwtGrantedAuthoritiesConverter(authorities);
		return converter;
	}
}
