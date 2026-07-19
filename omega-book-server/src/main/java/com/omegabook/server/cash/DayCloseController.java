package com.omegabook.server.cash;

import static com.omegabook.common.enums.Permission.CASH_MANAGE;
import static com.omegabook.common.enums.Permission.CASH_VIEW;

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
import com.omegabook.common.dto.cash.DayCloseDto;
import com.omegabook.common.dto.cash.DayClosePreviewDto;
import com.omegabook.common.dto.cash.DayCloseRequest;
import com.omegabook.common.dto.cash.LegacyAccountingDto;
import com.omegabook.common.dto.cash.LegacyCashCountDto;
import com.omegabook.common.dto.common.PageResponse;
import com.omegabook.server.access.RequiresPermission;
import com.omegabook.server.auth.CurrentEmployee;
import com.omegabook.server.common.Paging;

import jakarta.validation.Valid;

/** Kết toán ngày và phiếu của hệ thống cũ. */
@RestController
public class DayCloseController {

	private final DayCloseService dayCloseService;
	private final LegacyCashService legacyService;

	public DayCloseController(DayCloseService dayCloseService, LegacyCashService legacyService) {
		this.dayCloseService = dayCloseService;
		this.legacyService = legacyService;
	}

	@RequiresPermission(CASH_VIEW)
	@GetMapping(ApiPaths.DAY_CLOSES + ApiPaths.PREVIEW)
	public DayClosePreviewDto preview(@AuthenticationPrincipal Jwt jwt, @RequestParam(required = false) String storeId,
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
		return dayCloseService.preview(CurrentEmployee.from(jwt), storeId, date);
	}

	@RequiresPermission(CASH_MANAGE)
	@PostMapping(ApiPaths.DAY_CLOSES)
	@ResponseStatus(HttpStatus.CREATED)
	public DayCloseDto create(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody DayCloseRequest request) {
		return dayCloseService.create(CurrentEmployee.from(jwt), request);
	}

	@RequiresPermission(CASH_VIEW)
	@GetMapping(ApiPaths.DAY_CLOSES)
	public PageResponse<DayCloseDto> search(@AuthenticationPrincipal Jwt jwt,
			@RequestParam(required = false) String storeId,
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
			@RequestParam(defaultValue = "0") int page,
			@RequestParam(defaultValue = "" + Paging.DEFAULT_SIZE) int size) {
		return dayCloseService.search(CurrentEmployee.from(jwt), storeId, from, to, page, size);
	}

	@RequiresPermission(CASH_VIEW)
	@GetMapping(ApiPaths.DAY_CLOSES + "/{dayCloseId}")
	public DayCloseDto get(@AuthenticationPrincipal Jwt jwt, @PathVariable String dayCloseId) {
		return dayCloseService.get(CurrentEmployee.from(jwt), dayCloseId);
	}

	@RequiresPermission(CASH_VIEW)
	@GetMapping(ApiPaths.LEGACY_CASH_COUNTS)
	public PageResponse<LegacyCashCountDto> legacyCashCounts(
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
			@RequestParam(defaultValue = "0") int page,
			@RequestParam(defaultValue = "" + Paging.DEFAULT_SIZE) int size) {
		return legacyService.cashCounts(from, to, page, size);
	}

	@RequiresPermission(CASH_VIEW)
	@GetMapping(ApiPaths.LEGACY_CASH_COUNTS + "/{sheetId}")
	public LegacyCashCountDto legacyCashCount(@PathVariable String sheetId) {
		return legacyService.cashCount(sheetId);
	}

	@RequiresPermission(CASH_VIEW)
	@GetMapping(ApiPaths.LEGACY_ACCOUNTING_VOUCHERS)
	public PageResponse<LegacyAccountingDto> legacyAccountingVouchers(
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
			@RequestParam(defaultValue = "0") int page,
			@RequestParam(defaultValue = "" + Paging.DEFAULT_SIZE) int size) {
		return legacyService.accountingVouchers(from, to, page, size);
	}

	@RequiresPermission(CASH_VIEW)
	@GetMapping(ApiPaths.LEGACY_ACCOUNTING_VOUCHERS + "/{voucherId}")
	public LegacyAccountingDto legacyAccountingVoucher(@PathVariable String voucherId) {
		return legacyService.accountingVoucher(voucherId);
	}
}
