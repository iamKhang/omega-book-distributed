package com.omegabook.server.cash;

import static com.omegabook.common.enums.Permission.CASH_MANAGE;
import static com.omegabook.common.enums.Permission.CASH_VIEW;
import static com.omegabook.common.enums.Permission.SALE_CREATE;

import java.time.LocalDate;

import org.springframework.format.annotation.DateTimeFormat;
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
import com.omegabook.common.dto.cash.CashDropDto;
import com.omegabook.common.dto.cash.CashDropRequest;
import com.omegabook.common.dto.cash.CashSessionDto;
import com.omegabook.common.dto.cash.CashSessionSummaryDto;
import com.omegabook.common.dto.cash.CloseCashSessionRequest;
import com.omegabook.common.dto.cash.NoteRequest;
import com.omegabook.common.dto.cash.OpenCashSessionRequest;
import com.omegabook.common.dto.common.PageResponse;
import com.omegabook.common.enums.CashSessionStatus;
import com.omegabook.server.access.AnyEmployee;
import com.omegabook.server.access.RequiresPermission;
import com.omegabook.server.auth.CurrentEmployee;
import com.omegabook.server.common.Paging;
import com.omegabook.server.devices.DeviceService;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;

@RestController
public class CashSessionController {

	private final CashSessionService service;
	private final DeviceService devices;

	public CashSessionController(CashSessionService service, DeviceService devices) {
		this.service = service;
		this.devices = devices;
	}

	@RequiresPermission(SALE_CREATE)
	@PostMapping(ApiPaths.CASH_SESSIONS)
	@ResponseStatus(HttpStatus.CREATED)
	public CashSessionDto open(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody OpenCashSessionRequest request,
			HttpServletRequest http) {
		CurrentEmployee current = CurrentEmployee.from(jwt);
		return service.open(current, request, devices.check(http, current));
	}

	@RequiresPermission(CASH_VIEW)
	@GetMapping(ApiPaths.CASH_SESSIONS)
	public PageResponse<CashSessionSummaryDto> search(@AuthenticationPrincipal Jwt jwt,
			@RequestParam(required = false) String storeId, @RequestParam(required = false) String registerId,
			@RequestParam(required = false) CashSessionStatus status,
			@RequestParam(required = false) Boolean pendingReview,
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
			@RequestParam(defaultValue = "0") int page,
			@RequestParam(defaultValue = "" + Paging.DEFAULT_SIZE) int size) {
		return service.search(CurrentEmployee.from(jwt), storeId, registerId, status, pendingReview, from, to, page,
				size);
	}

	/** Người có quyền xem quỹ xem đủ; thu ngân xem ca đang mở ở cửa hàng mình (đếm mù) và ca mình tham gia. */
	@AnyEmployee
	@GetMapping(ApiPaths.CASH_SESSIONS + "/{sessionId}")
	public CashSessionDto get(@AuthenticationPrincipal Jwt jwt, @PathVariable String sessionId) {
		return service.get(CurrentEmployee.from(jwt), sessionId);
	}

	@RequiresPermission({ SALE_CREATE, CASH_MANAGE })
	@PostMapping(ApiPaths.CASH_SESSIONS + "/{sessionId}" + ApiPaths.DROPS)
	@ResponseStatus(HttpStatus.CREATED)
	public CashDropDto drop(@AuthenticationPrincipal Jwt jwt, @PathVariable String sessionId,
			@Valid @RequestBody CashDropRequest request, HttpServletRequest http) {
		CurrentEmployee current = CurrentEmployee.from(jwt);
		return service.drop(current, sessionId, request, devices.check(http, current));
	}

	@RequiresPermission({ SALE_CREATE, CASH_MANAGE })
	@PostMapping(ApiPaths.CASH_SESSIONS + "/{sessionId}" + ApiPaths.CLOSE)
	public CashSessionDto close(@AuthenticationPrincipal Jwt jwt, @PathVariable String sessionId,
			@Valid @RequestBody CloseCashSessionRequest request, HttpServletRequest http) {
		CurrentEmployee current = CurrentEmployee.from(jwt);
		return service.close(current, sessionId, request, devices.check(http, current));
	}

	/** Người mở, kết, đồng kiểm ca hoặc quản lý quỹ ghi lí do chênh lệch. */
	@AnyEmployee
	@PutMapping(ApiPaths.CASH_SESSIONS + "/{sessionId}" + ApiPaths.EXPLANATION)
	public CashSessionDto explain(@AuthenticationPrincipal Jwt jwt, @PathVariable String sessionId,
			@Valid @RequestBody NoteRequest request) {
		return service.explain(CurrentEmployee.from(jwt), sessionId, request);
	}

	@RequiresPermission(CASH_MANAGE)
	@PostMapping(ApiPaths.CASH_SESSIONS + "/{sessionId}" + ApiPaths.REVIEW)
	public CashSessionDto review(@AuthenticationPrincipal Jwt jwt, @PathVariable String sessionId,
			@Valid @RequestBody NoteRequest request) {
		return service.review(CurrentEmployee.from(jwt), sessionId, request);
	}
}
