package com.omegabook.server.purchasing;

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
import com.omegabook.server.auth.CurrentEmployee;
import com.omegabook.server.common.Paging;

import jakarta.validation.Valid;

import com.omegabook.common.dto.purchasing.SupplierReturnDto;
import com.omegabook.common.dto.purchasing.SupplierReturnRequest;
import com.omegabook.server.access.RequiresPermission;

@RestController
public class SupplierReturnController {

	private final SupplierReturnService service;

	public SupplierReturnController(SupplierReturnService service) {
		this.service = service;
	}

	@RequiresPermission(SUPPLIER_RETURN_VIEW)
	@GetMapping(ApiPaths.SUPPLIER_RETURNS)
	public PageResponse<SupplierReturnDto> search(@AuthenticationPrincipal Jwt jwt,
			@RequestParam(required = false) String q, @RequestParam(required = false) String supplierId,
			@RequestParam(required = false) String storeId,
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
			@RequestParam(defaultValue = "0") int page,
			@RequestParam(defaultValue = "" + Paging.DEFAULT_SIZE) int size) {
		return service.search(CurrentEmployee.from(jwt), q, supplierId, storeId, from, to, page, size);
	}

	@RequiresPermission(SUPPLIER_RETURN_VIEW)
	@GetMapping(ApiPaths.SUPPLIER_RETURNS + "/{supplierReturnId}")
	public SupplierReturnDto get(@AuthenticationPrincipal Jwt jwt, @PathVariable String supplierReturnId) {
		return service.get(CurrentEmployee.from(jwt), supplierReturnId);
	}

	@RequiresPermission(SUPPLIER_RETURN_CREATE)
	@PostMapping(ApiPaths.SUPPLIER_RETURNS)
	@ResponseStatus(HttpStatus.CREATED)
	public SupplierReturnDto create(@AuthenticationPrincipal Jwt jwt,
			@Valid @RequestBody SupplierReturnRequest request) {
		return service.create(CurrentEmployee.from(jwt), request);
	}
}
