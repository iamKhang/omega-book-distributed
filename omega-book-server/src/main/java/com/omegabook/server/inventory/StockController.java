package com.omegabook.server.inventory;

import static com.omegabook.common.enums.Permission.*;

import java.util.List;
import java.time.LocalDate;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.omegabook.common.api.ApiPaths;
import com.omegabook.common.dto.common.PageResponse;
import com.omegabook.server.auth.CurrentEmployee;
import com.omegabook.server.common.Paging;

import jakarta.validation.Valid;

import com.omegabook.common.dto.inventory.MinQuantityRequest;
import com.omegabook.common.dto.inventory.StockLevelDto;
import com.omegabook.common.dto.inventory.StockMovementDto;
import com.omegabook.common.dto.inventory.StockSummaryDto;
import com.omegabook.common.dto.inventory.StoreDto;
import com.omegabook.common.enums.MovementType;
import com.omegabook.common.enums.ProductKind;
import com.omegabook.common.enums.StockBucket;
import com.omegabook.server.access.AnyEmployee;
import com.omegabook.server.access.RequiresPermission;

@RestController
public class StockController {

	private final StockQueryService service;

	public StockController(StockQueryService service) {
		this.service = service;
	}

	@AnyEmployee
	@GetMapping(ApiPaths.STORES)
	public List<StoreDto> stores() {
		return service.stores();
	}

	@RequiresPermission(STOCK_VIEW)
	@GetMapping(ApiPaths.STOCK_LEVELS)
	public PageResponse<StockLevelDto> levels(@AuthenticationPrincipal Jwt jwt,
			@RequestParam(required = false) String storeId, @RequestParam(required = false) String q,
			@RequestParam(required = false) ProductKind kind,
			@RequestParam(defaultValue = "false") boolean lowOnly, @RequestParam(defaultValue = "0") int page,
			@RequestParam(defaultValue = "" + Paging.DEFAULT_SIZE) int size) {
		return service.levels(CurrentEmployee.from(jwt), storeId, q, kind, lowOnly, page, size);
	}

	@RequiresPermission(STOCK_LEVEL_EDIT)
	@PutMapping(ApiPaths.STOCK_LEVELS + "/{productId}" + ApiPaths.MIN_QUANTITY)
	public StockLevelDto setMinQuantity(@AuthenticationPrincipal Jwt jwt, @PathVariable String productId,
			@Valid @RequestBody MinQuantityRequest request) {
		return service.setMinQuantity(CurrentEmployee.from(jwt), productId, request.minQuantity());
	}

	@RequiresPermission(STOCK_VIEW)
	@GetMapping(ApiPaths.STOCK_MOVEMENTS)
	public PageResponse<StockMovementDto> movements(@AuthenticationPrincipal Jwt jwt,
			@RequestParam(required = false) String storeId, @RequestParam(required = false) String productId,
			@RequestParam(required = false) MovementType type, @RequestParam(required = false) StockBucket bucket,
			@RequestParam(required = false) String referenceId,
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
			@RequestParam(defaultValue = "0") int page,
			@RequestParam(defaultValue = "" + Paging.DEFAULT_SIZE) int size) {
		return service.movements(CurrentEmployee.from(jwt), storeId, productId, type, bucket, referenceId, from, to,
				page, size);
	}

	@RequiresPermission(STOCK_VIEW)
	@GetMapping(ApiPaths.STOCK_SUMMARY)
	public List<StockSummaryDto> summary(@AuthenticationPrincipal Jwt jwt,
			@RequestParam(required = false) String storeId, @RequestParam(required = false) StockBucket bucket,
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
		return service.summary(CurrentEmployee.from(jwt), storeId, bucket, from, to);
	}
}
