package com.omegabook.server.inventory;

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

import com.omegabook.common.dto.inventory.WriteOffDto;
import com.omegabook.common.dto.inventory.WriteOffRequest;
import com.omegabook.server.access.RequiresPermission;

@RestController
public class WriteOffController {

	private final WriteOffService service;

	public WriteOffController(WriteOffService service) {
		this.service = service;
	}

	@RequiresPermission(WRITE_OFF_VIEW)
	@GetMapping(ApiPaths.WRITE_OFFS)
	public PageResponse<WriteOffDto> search(@AuthenticationPrincipal Jwt jwt, @RequestParam(required = false) String q,
			@RequestParam(required = false) String storeId,
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
			@RequestParam(defaultValue = "0") int page,
			@RequestParam(defaultValue = "" + Paging.DEFAULT_SIZE) int size) {
		return service.search(CurrentEmployee.from(jwt), q, storeId, from, to, page, size);
	}

	@RequiresPermission(WRITE_OFF_VIEW)
	@GetMapping(ApiPaths.WRITE_OFFS + "/{writeOffId}")
	public WriteOffDto get(@AuthenticationPrincipal Jwt jwt, @PathVariable String writeOffId) {
		return service.get(CurrentEmployee.from(jwt), writeOffId);
	}

	@RequiresPermission(WRITE_OFF_CREATE)
	@PostMapping(ApiPaths.WRITE_OFFS)
	@ResponseStatus(HttpStatus.CREATED)
	public WriteOffDto create(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody WriteOffRequest request) {
		return service.create(CurrentEmployee.from(jwt), request);
	}
}
