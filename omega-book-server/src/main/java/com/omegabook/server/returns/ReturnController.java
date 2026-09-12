package com.omegabook.server.returns;

import static com.omegabook.common.enums.Permission.*;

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
import com.omegabook.common.dto.returns.ApproveReturnRequest;
import com.omegabook.common.dto.returns.ReturnOrderDto;
import com.omegabook.common.dto.returns.ReturnOrderSummaryDto;
import com.omegabook.common.dto.returns.ReturnQuoteDto;
import com.omegabook.common.dto.returns.ReturnQuoteRequest;
import com.omegabook.common.dto.returns.ReturnRequest;
import com.omegabook.common.dto.returns.ReturnableBillDto;
import com.omegabook.common.enums.RefundStatus;
import com.omegabook.common.enums.ReturnStatus;
import com.omegabook.common.enums.ReturnType;
import com.omegabook.server.auth.CurrentEmployee;
import com.omegabook.server.common.Paging;
import com.omegabook.server.access.RequiresPermission;
import com.omegabook.server.devices.DeviceService;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;

@RestController
public class ReturnController {

	private final ReturnService returnService;
	private final DeviceService devices;

	public ReturnController(ReturnService returnService, DeviceService devices) {
		this.returnService = returnService;
		this.devices = devices;
	}

	@RequiresPermission(RETURN_CREATE)
	@GetMapping(ApiPaths.BILLS + "/{orderId}" + ApiPaths.RETURNABLE)
	public ReturnableBillDto returnable(@PathVariable String orderId) {
		return returnService.returnable(orderId);
	}

	@RequiresPermission(RETURN_VIEW)
	@GetMapping(ApiPaths.RETURNS)
	public PageResponse<ReturnOrderSummaryDto> search(@RequestParam(required = false) String q,
			@RequestParam(required = false) ReturnType type, @RequestParam(required = false) ReturnStatus status,
			@RequestParam(required = false) RefundStatus refundStatus,
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
			@RequestParam(defaultValue = "0") int page,
			@RequestParam(defaultValue = "" + Paging.DEFAULT_SIZE) int size) {
		return returnService.search(new ReturnFilter(q, type, status, refundStatus, from, to), page, size);
	}

	@RequiresPermission(RETURN_VIEW)
	@GetMapping(ApiPaths.RETURNS + "/{returnOrderId}")
	public ReturnOrderDto get(@PathVariable String returnOrderId) {
		return returnService.get(returnOrderId);
	}

	@RequiresPermission(RETURN_CREATE)
	@PostMapping(ApiPaths.RETURNS_QUOTE)
	public ReturnQuoteDto quote(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody ReturnQuoteRequest request) {
		return returnService.quote(CurrentEmployee.from(jwt), request);
	}

	@RequiresPermission(RETURN_CREATE)
	@PostMapping(ApiPaths.RETURNS)
	@ResponseStatus(HttpStatus.CREATED)
	public ReturnOrderDto create(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody ReturnRequest request) {
		return returnService.create(CurrentEmployee.from(jwt), request);
	}

	@RequiresPermission(RETURN_APPROVE)
	@PostMapping(ApiPaths.RETURNS + "/{returnOrderId}" + ApiPaths.APPROVE)
	public ReturnOrderDto approve(@AuthenticationPrincipal Jwt jwt, @PathVariable String returnOrderId,
			@RequestBody(required = false) ApproveReturnRequest request, HttpServletRequest http) {
		CurrentEmployee current = CurrentEmployee.from(jwt);
		return returnService.approve(current, returnOrderId, request, devices.check(http, current));
	}

	@RequiresPermission(RETURN_APPROVE)
	@PostMapping(ApiPaths.RETURNS + "/{returnOrderId}" + ApiPaths.REJECT)
	public ReturnOrderDto reject(@AuthenticationPrincipal Jwt jwt, @PathVariable String returnOrderId) {
		return returnService.reject(CurrentEmployee.from(jwt), returnOrderId);
	}
}
