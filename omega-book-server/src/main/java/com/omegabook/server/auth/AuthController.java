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

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;

@RestController
public class AuthController {

	private final AuthService authService;
	private final DeviceService deviceService;

	public AuthController(AuthService authService, DeviceService deviceService) {
		this.authService = authService;
		this.deviceService = deviceService;
	}

	@PublicEndpoint
	@PostMapping(ApiPaths.AUTH_LOGIN)
	public LoginResponse login(@Valid @RequestBody LoginRequest request, HttpServletRequest http) {
		return authService.login(request, http.getRemoteAddr(), ClientIdentity.from(http),
				employeeId -> deviceService.loginDevice(http, employeeId));
	}

	@AnyEmployee
	@PostMapping(ApiPaths.AUTH_LOGOUT)
	@ResponseStatus(HttpStatus.NO_CONTENT)
	public void logout(@AuthenticationPrincipal Jwt jwt) {
		authService.logout(CurrentEmployee.from(jwt));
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
