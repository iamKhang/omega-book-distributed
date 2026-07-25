package com.omegabook.server.staff;

import static com.omegabook.common.enums.Permission.EMPLOYEE_MANAGE;
import static com.omegabook.common.enums.Permission.SHIFT_VIEW;

import java.time.LocalDate;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.omegabook.common.api.ApiPaths;
import com.omegabook.common.dto.common.PageResponse;
import com.omegabook.common.dto.staff.LoginSessionDto;
import com.omegabook.server.access.RequiresPermission;
import com.omegabook.server.auth.CurrentEmployee;
import com.omegabook.server.common.Paging;

@RestController
public class LoginSessionController {

	private final LoginSessionService service;

	public LoginSessionController(LoginSessionService service) {
		this.service = service;
	}

	@RequiresPermission(SHIFT_VIEW)
	@GetMapping(ApiPaths.LOGIN_SESSIONS)
	public PageResponse<LoginSessionDto> search(@AuthenticationPrincipal Jwt jwt,
			@RequestParam(required = false) String storeId, @RequestParam(required = false) String employeeId,
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
			@RequestParam(defaultValue = "false") boolean openOnly, @RequestParam(defaultValue = "0") int page,
			@RequestParam(defaultValue = "" + Paging.DEFAULT_SIZE) int size) {
		return service.search(CurrentEmployee.from(jwt), storeId, employeeId, from, to, openOnly, page, size);
	}

	@RequiresPermission(EMPLOYEE_MANAGE)
	@PostMapping(ApiPaths.LOGIN_SESSIONS + "/{sessionId}" + ApiPaths.END)
	public LoginSessionDto end(@AuthenticationPrincipal Jwt jwt, @PathVariable String sessionId) {
		return service.end(CurrentEmployee.from(jwt), sessionId);
	}
}
