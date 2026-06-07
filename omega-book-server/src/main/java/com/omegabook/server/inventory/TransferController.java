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

import com.omegabook.common.dto.inventory.ReceiveTransferRequest;
import com.omegabook.common.dto.inventory.TransferDto;
import com.omegabook.common.dto.inventory.TransferRequest;
import com.omegabook.common.dto.purchasing.ReasonRequest;
import com.omegabook.common.enums.TransferStatus;
import com.omegabook.server.access.RequiresPermission;

@RestController
public class TransferController {

	private final TransferService service;

	public TransferController(TransferService service) {
		this.service = service;
	}

	@RequiresPermission(TRANSFER_VIEW)
	@GetMapping(ApiPaths.TRANSFERS)
	public PageResponse<TransferDto> search(@AuthenticationPrincipal Jwt jwt, @RequestParam(required = false) String q,
			@RequestParam(required = false) TransferStatus status, @RequestParam(required = false) String storeId,
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
			@RequestParam(defaultValue = "0") int page,
			@RequestParam(defaultValue = "" + Paging.DEFAULT_SIZE) int size) {
		return service.search(CurrentEmployee.from(jwt), q, status, storeId, from, to, page, size);
	}

	@RequiresPermission(TRANSFER_VIEW)
	@GetMapping(ApiPaths.TRANSFERS + "/{transferId}")
	public TransferDto get(@AuthenticationPrincipal Jwt jwt, @PathVariable String transferId) {
		return service.get(CurrentEmployee.from(jwt), transferId);
	}

	@RequiresPermission(TRANSFER_CREATE)
	@PostMapping(ApiPaths.TRANSFERS)
	@ResponseStatus(HttpStatus.CREATED)
	public TransferDto create(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody TransferRequest request) {
		return service.create(CurrentEmployee.from(jwt), request);
	}

	@RequiresPermission(TRANSFER_RECEIVE)
	@PostMapping(ApiPaths.TRANSFERS + "/{transferId}" + ApiPaths.RECEIVE)
	public TransferDto receive(@AuthenticationPrincipal Jwt jwt, @PathVariable String transferId,
			@Valid @RequestBody ReceiveTransferRequest request) {
		return service.receive(CurrentEmployee.from(jwt), transferId, request);
	}

	@RequiresPermission(TRANSFER_CANCEL)
	@PostMapping(ApiPaths.TRANSFERS + "/{transferId}" + ApiPaths.CANCEL)
	public TransferDto cancel(@AuthenticationPrincipal Jwt jwt, @PathVariable String transferId,
			@Valid @RequestBody ReasonRequest request) {
		return service.cancel(CurrentEmployee.from(jwt), transferId, request.reason());
	}
}
