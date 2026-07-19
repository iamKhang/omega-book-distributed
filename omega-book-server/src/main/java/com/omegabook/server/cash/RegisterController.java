package com.omegabook.server.cash;

import static com.omegabook.common.enums.Permission.CASH_MANAGE;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.omegabook.common.api.ApiPaths;
import com.omegabook.common.dto.cash.CashSessionDto;
import com.omegabook.common.dto.cash.CashSettingsDto;
import com.omegabook.common.dto.cash.CashSettingsRequest;
import com.omegabook.common.dto.cash.RegisterDto;
import com.omegabook.common.dto.cash.RegisterRequest;
import com.omegabook.server.access.AnyEmployee;
import com.omegabook.server.access.RequiresPermission;
import com.omegabook.server.auth.CurrentEmployee;

import jakarta.validation.Valid;

/** Quầy thu ngân và cài đặt quỹ của cửa hàng. Thu ngân xem quầy của cửa hàng gốc; quyền kiểm trong service. */
@RestController
public class RegisterController {

	private final RegisterService registerService;
	private final CashSessionService sessionService;

	public RegisterController(RegisterService registerService, CashSessionService sessionService) {
		this.registerService = registerService;
		this.sessionService = sessionService;
	}

	@AnyEmployee
	@GetMapping(ApiPaths.REGISTERS)
	public List<RegisterDto> list(@AuthenticationPrincipal Jwt jwt, @RequestParam(required = false) String storeId) {
		return registerService.list(CurrentEmployee.from(jwt), storeId);
	}

	@RequiresPermission(CASH_MANAGE)
	@PostMapping(ApiPaths.REGISTERS)
	@ResponseStatus(HttpStatus.CREATED)
	public RegisterDto create(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody RegisterRequest request) {
		return registerService.create(CurrentEmployee.from(jwt), request);
	}

	@RequiresPermission(CASH_MANAGE)
	@PutMapping(ApiPaths.REGISTERS + "/{registerId}")
	public RegisterDto update(@AuthenticationPrincipal Jwt jwt, @PathVariable String registerId,
			@Valid @RequestBody RegisterRequest request) {
		return registerService.update(CurrentEmployee.from(jwt), registerId, request);
	}

	@AnyEmployee
	@GetMapping(ApiPaths.REGISTERS + "/{registerId}" + ApiPaths.SESSION)
	public CashSessionDto openSession(@AuthenticationPrincipal Jwt jwt, @PathVariable String registerId) {
		return sessionService.openAt(CurrentEmployee.from(jwt), registerId);
	}

	@AnyEmployee
	@GetMapping(ApiPaths.CASH_SETTINGS + "/{storeId}")
	public CashSettingsDto settings(@AuthenticationPrincipal Jwt jwt, @PathVariable String storeId) {
		return registerService.settings(CurrentEmployee.from(jwt), storeId);
	}

	@RequiresPermission(CASH_MANAGE)
	@PutMapping(ApiPaths.CASH_SETTINGS + "/{storeId}")
	public CashSettingsDto updateSettings(@AuthenticationPrincipal Jwt jwt, @PathVariable String storeId,
			@Valid @RequestBody CashSettingsRequest request) {
		return registerService.updateSettings(CurrentEmployee.from(jwt), storeId, request);
	}
}
