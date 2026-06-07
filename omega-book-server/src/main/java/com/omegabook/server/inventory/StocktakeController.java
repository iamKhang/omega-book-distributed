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
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.omegabook.common.api.ApiPaths;
import com.omegabook.common.dto.common.PageResponse;
import com.omegabook.server.auth.CurrentEmployee;
import com.omegabook.server.common.Paging;

import jakarta.validation.Valid;

import com.omegabook.common.dto.inventory.CountRequest;
import com.omegabook.common.dto.inventory.StocktakeDto;
import com.omegabook.common.dto.inventory.StocktakeRequest;
import com.omegabook.common.enums.StocktakeStatus;
import com.omegabook.server.access.RequiresPermission;

@RestController
public class StocktakeController {

	private final StocktakeService service;

	public StocktakeController(StocktakeService service) {
		this.service = service;
	}

	@RequiresPermission(STOCKTAKE_VIEW)
	@GetMapping(ApiPaths.STOCKTAKES)
	public PageResponse<StocktakeDto> search(@AuthenticationPrincipal Jwt jwt,
			@RequestParam(required = false) String q, @RequestParam(required = false) StocktakeStatus status,
			@RequestParam(required = false) String storeId,
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
			@RequestParam(defaultValue = "0") int page,
			@RequestParam(defaultValue = "" + Paging.DEFAULT_SIZE) int size) {
		return service.search(CurrentEmployee.from(jwt), q, status, storeId, from, to, page, size);
	}

	@RequiresPermission(STOCKTAKE_VIEW)
	@GetMapping(ApiPaths.STOCKTAKES + "/{stocktakeId}")
	public StocktakeDto get(@AuthenticationPrincipal Jwt jwt, @PathVariable String stocktakeId) {
		return service.get(CurrentEmployee.from(jwt), stocktakeId);
	}

	@RequiresPermission(STOCKTAKE_OPEN)
	@PostMapping(ApiPaths.STOCKTAKES)
	@ResponseStatus(HttpStatus.CREATED)
	public StocktakeDto open(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody StocktakeRequest request) {
		return service.open(CurrentEmployee.from(jwt), request);
	}

	@RequiresPermission(STOCKTAKE_COUNT)
	@PutMapping(ApiPaths.STOCKTAKES + "/{stocktakeId}" + ApiPaths.COUNTS)
	public StocktakeDto count(@AuthenticationPrincipal Jwt jwt, @PathVariable String stocktakeId,
			@Valid @RequestBody CountRequest request) {
		return service.count(CurrentEmployee.from(jwt), stocktakeId, request);
	}

	@RequiresPermission(STOCKTAKE_BALANCE)
	@PostMapping(ApiPaths.STOCKTAKES + "/{stocktakeId}" + ApiPaths.BALANCE)
	public StocktakeDto balance(@AuthenticationPrincipal Jwt jwt, @PathVariable String stocktakeId) {
		return service.balance(CurrentEmployee.from(jwt), stocktakeId);
	}

	@RequiresPermission(STOCKTAKE_BALANCE)
	@PostMapping(ApiPaths.STOCKTAKES + "/{stocktakeId}" + ApiPaths.CANCEL)
	public StocktakeDto cancel(@AuthenticationPrincipal Jwt jwt, @PathVariable String stocktakeId) {
		return service.cancel(CurrentEmployee.from(jwt), stocktakeId);
	}
}
