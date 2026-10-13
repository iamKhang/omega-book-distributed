package com.omegabook.server.auth;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.omegabook.common.api.ApiPaths;
import com.omegabook.server.access.AnyEmployee;
import com.omegabook.server.access.PublicEndpoint;
import com.omegabook.common.dto.auth.ChangePasswordRequest;
import com.omegabook.common.dto.auth.LoginRequest;
import com.omegabook.common.dto.auth.LoginResponse;
import com.omegabook.common.dto.auth.SessionDto;
import com.omegabook.server.devices.DeviceService;
import com.omegabook.server.releases.ClientIdentity;

import io.swagger.v3.oas.annotations.Operation;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;

@RestController
public class AuthController {

	private final AuthService authService;
	private final DeviceService deviceService;
	private final WebSessionCookies webCookies;

	public AuthController(AuthService authService, DeviceService deviceService, WebSessionCookies webCookies) {
		this.authService = authService;
		this.deviceService = deviceService;
		this.webCookies = webCookies;
	}

	@PublicEndpoint
	@PostMapping(ApiPaths.AUTH_LOGIN)
	@Operation(summary = "Đăng nhập", description = "JavaFX, Swing: token trong accessToken, gửi lại bằng "
			+ "Authorization: Bearer. Bản web (header X-Omega-Client-App: web, kèm X-XSRF-TOKEN): token chỉ nằm trong "
			+ "cookie HttpOnly OMEGA_SESSION (Path=/api), accessToken để trống.")
	public LoginResponse login(@Valid @RequestBody LoginRequest request, HttpServletRequest http,
			HttpServletResponse response) {
		ClientIdentity client = ClientIdentity.from(http);
		LoginResponse login = authService.login(request, http.getRemoteAddr(), client,
				employeeId -> deviceService.loginDevice(http, employeeId));
		if (!client.isWeb()) {
			return login;
		}
		webCookies.issue(response, login.accessToken());
		return new LoginResponse(null, login.expiresAt(), login.shiftId(), login.employee(), login.access());
	}

	@AnyEmployee
	@PostMapping(ApiPaths.AUTH_LOGOUT)
	@ResponseStatus(HttpStatus.NO_CONTENT)
	@Operation(summary = "Đăng xuất (đóng phiên đăng nhập; bản web: xoá cookie phiên)")
	public void logout(@AuthenticationPrincipal Jwt jwt, HttpServletRequest http, HttpServletResponse response) {
		authService.logout(CurrentEmployee.from(jwt));
		if (WebSessionCookies.isWeb(http) || WebSessionCookies.sessionToken(http) != null) {
			webCookies.clear(response);
		}
	}

	@PublicEndpoint
	@GetMapping(ApiPaths.AUTH_CSRF)
	@ResponseStatus(HttpStatus.NO_CONTENT)
	@Operation(summary = "Bản web: nhận cookie chống CSRF XSRF-TOKEN (khi chưa có) trước khi đăng nhập")
	public void csrf() {
		// Cookie do WebCsrf.EagerCookieFilter đặt cho mọi yêu cầu của bản web.
	}

	@AnyEmployee
	@GetMapping(ApiPaths.AUTH_ME)
	public SessionDto me(@AuthenticationPrincipal Jwt jwt) {
		return authService.session(CurrentEmployee.from(jwt));
	}

	@PublicEndpoint
	@PostMapping(ApiPaths.AUTH_CHANGE_PASSWORD)
	@ResponseStatus(HttpStatus.NO_CONTENT)
	public void changePassword(@Valid @RequestBody ChangePasswordRequest request) {
		authService.changePassword(request);
	}
}
