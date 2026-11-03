package com.omegabook.server.pettycash;

import static com.omegabook.common.enums.Permission.PETTY_CASH_APPROVE;
import static com.omegabook.common.enums.Permission.PETTY_CASH_CREATE;
import static com.omegabook.common.enums.Permission.PETTY_CASH_VIEW;

import java.time.LocalDate;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.omegabook.common.api.ApiPaths;
import com.omegabook.common.dto.common.PageResponse;
import com.omegabook.common.dto.pettycash.PettyCashDto;
import com.omegabook.common.dto.pettycash.PettyCashPolicyDto;
import com.omegabook.common.dto.pettycash.PettyCashRequest;
import com.omegabook.common.dto.pettycash.PettyCashSummaryDto;
import com.omegabook.common.dto.pettycash.VoidPettyCashRequest;
import com.omegabook.common.enums.PettyCashCategory;
import com.omegabook.common.enums.PettyCashKind;
import com.omegabook.common.enums.PettyCashStatus;
import com.omegabook.server.access.AnyEmployee;
import com.omegabook.server.access.RequiresPermission;
import com.omegabook.server.auth.CurrentEmployee;
import com.omegabook.server.common.Paging;
import com.omegabook.server.devices.DeviceService;
import com.omegabook.server.pettycash.PettyCashService.PettyCashFilter;

import io.swagger.v3.oas.annotations.Operation;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;

/** Phiếu thu, phiếu chi quỹ tiền mặt (V17). PDF của phiếu: {@code DocumentController}. */
@RestController
public class PettyCashController {

	private final PettyCashService service;
	private final DeviceService devices;

	public PettyCashController(PettyCashService service, DeviceService devices) {
		this.service = service;
		this.devices = devices;
	}

	@RequiresPermission(PETTY_CASH_CREATE)
	@PostMapping(ApiPaths.PETTY_CASH)
	@ResponseStatus(HttpStatus.CREATED)
	@Operation(summary = "Lập phiếu thu / phiếu chi trong ca đang mở của quầy (bản web: quầy của máy)")
	public PettyCashDto create(@AuthenticationPrincipal Jwt jwt,
			@Valid @RequestBody PettyCashRequest request, HttpServletRequest http) {
		CurrentEmployee current = CurrentEmployee.from(jwt);
		return service.create(current, request, devices.check(http, current));
	}

	@RequiresPermission(PETTY_CASH_VIEW)
	@GetMapping(ApiPaths.PETTY_CASH)
	@Operation(summary = "Danh sách phiếu thu / phiếu chi")
	public PageResponse<PettyCashDto> search(@AuthenticationPrincipal Jwt jwt,
			@RequestParam(required = false) String storeId, @RequestParam(required = false) PettyCashKind kind,
			@RequestParam(required = false) PettyCashCategory category,
			@RequestParam(required = false) PettyCashStatus status, @RequestParam(required = false) String sessionId,
			@RequestParam(required = false) String registerId,
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
			@RequestParam(required = false) String q, @RequestParam(defaultValue = "0") int page,
			@RequestParam(defaultValue = "" + Paging.DEFAULT_SIZE) int size) {
		return service.search(CurrentEmployee.from(jwt),
				new PettyCashFilter(storeId, kind, category, status, sessionId, registerId, from, to, q), page, size);
	}

	@RequiresPermission(PETTY_CASH_VIEW)
	@GetMapping(ApiPaths.PETTY_CASH_SUMMARY)
	@Operation(summary = "Tổng phiếu chi, phiếu thu theo bộ lọc")
	public PettyCashSummaryDto summary(@AuthenticationPrincipal Jwt jwt,
			@RequestParam(required = false) String storeId, @RequestParam(required = false) PettyCashKind kind,
			@RequestParam(required = false) PettyCashCategory category,
			@RequestParam(required = false) PettyCashStatus status, @RequestParam(required = false) String sessionId,
			@RequestParam(required = false) String registerId,
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
			@RequestParam(required = false) String q) {
		return service.summary(CurrentEmployee.from(jwt),
				new PettyCashFilter(storeId, kind, category, status, sessionId, registerId, from, to, q));
	}

	/** Hạn mức duyệt chi, khoản mục (ai đăng nhập cũng xem được, để dựng hộp lập phiếu). */
	@AnyEmployee
	@GetMapping(ApiPaths.PETTY_CASH_POLICY)
	@Operation(summary = "Hạn mức phiếu chi không cần duyệt và khoản mục")
	public PettyCashPolicyDto policy(@AuthenticationPrincipal Jwt jwt) {
		return service.policy(CurrentEmployee.from(jwt));
	}

	@RequiresPermission({ PETTY_CASH_VIEW, PETTY_CASH_CREATE })
	@GetMapping(ApiPaths.PETTY_CASH + "/{pettyCashId}")
	@Operation(summary = "Chi tiết phiếu thu / chi, kèm lịch sử")
	public PettyCashDto get(@AuthenticationPrincipal Jwt jwt, @PathVariable String pettyCashId) {
		return service.get(CurrentEmployee.from(jwt), pettyCashId);
	}

	@RequiresPermission(PETTY_CASH_APPROVE)
	@PostMapping(ApiPaths.PETTY_CASH + "/{pettyCashId}" + ApiPaths.VOID)
	@Operation(summary = "Huỷ phiếu thu / chi (khi ca còn mở)")
	public PettyCashDto voidSlip(@AuthenticationPrincipal Jwt jwt, @PathVariable String pettyCashId,
			@Valid @RequestBody VoidPettyCashRequest request) {
		return service.voidSlip(CurrentEmployee.from(jwt), pettyCashId, request);
	}
}
