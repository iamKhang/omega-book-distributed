package com.omegabook.server.purchasing;

import static com.omegabook.common.enums.Permission.*;

import java.util.List;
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

import com.omegabook.common.dto.purchasing.PurchaseOrderDto;
import com.omegabook.common.dto.purchasing.PurchaseOrderRequest;
import com.omegabook.common.dto.purchasing.ReasonRequest;
import com.omegabook.common.dto.purchasing.ReorderSuggestionDto;
import com.omegabook.common.enums.PurchaseOrderStatus;
import com.omegabook.server.access.RequiresPermission;

@RestController
public class PurchaseOrderController {

	private final PurchaseOrderService service;

	public PurchaseOrderController(PurchaseOrderService service) {
		this.service = service;
	}

	@RequiresPermission(PURCHASE_ORDER_VIEW)
	@GetMapping(ApiPaths.PURCHASE_ORDERS)
	public PageResponse<PurchaseOrderDto> search(@AuthenticationPrincipal Jwt jwt,
			@RequestParam(required = false) String q, @RequestParam(required = false) PurchaseOrderStatus status,
			@RequestParam(required = false) String supplierId, @RequestParam(required = false) String storeId,
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
			@RequestParam(defaultValue = "0") int page,
			@RequestParam(defaultValue = "" + Paging.DEFAULT_SIZE) int size) {
		return service.search(CurrentEmployee.from(jwt), q, status, supplierId, storeId, from, to, page, size);
	}

	@RequiresPermission(PURCHASE_ORDER_MANAGE)
	@GetMapping(ApiPaths.PURCHASE_ORDER_SUGGESTIONS)
	public List<ReorderSuggestionDto> suggestions(@AuthenticationPrincipal Jwt jwt) {
		return service.suggestions(CurrentEmployee.from(jwt));
	}

	@RequiresPermission(PURCHASE_ORDER_VIEW)
	@GetMapping(ApiPaths.PURCHASE_ORDERS + "/{purchaseOrderId}")
	public PurchaseOrderDto get(@AuthenticationPrincipal Jwt jwt, @PathVariable String purchaseOrderId) {
		return service.get(CurrentEmployee.from(jwt), purchaseOrderId);
	}

	@RequiresPermission(PURCHASE_ORDER_MANAGE)
	@PostMapping(ApiPaths.PURCHASE_ORDERS)
	@ResponseStatus(HttpStatus.CREATED)
	public PurchaseOrderDto create(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody PurchaseOrderRequest request) {
		return service.create(CurrentEmployee.from(jwt), request);
	}

	@RequiresPermission(PURCHASE_ORDER_MANAGE)
	@PutMapping(ApiPaths.PURCHASE_ORDERS + "/{purchaseOrderId}")
	public PurchaseOrderDto update(@AuthenticationPrincipal Jwt jwt, @PathVariable String purchaseOrderId,
			@Valid @RequestBody PurchaseOrderRequest request) {
		return service.update(CurrentEmployee.from(jwt), purchaseOrderId, request);
	}

	@RequiresPermission(PURCHASE_ORDER_MANAGE)
	@PostMapping(ApiPaths.PURCHASE_ORDERS + "/{purchaseOrderId}" + ApiPaths.PLACE)
	public PurchaseOrderDto place(@AuthenticationPrincipal Jwt jwt, @PathVariable String purchaseOrderId) {
		return service.place(CurrentEmployee.from(jwt), purchaseOrderId);
	}

	@RequiresPermission(PURCHASE_ORDER_MANAGE)
	@PostMapping(ApiPaths.PURCHASE_ORDERS + "/{purchaseOrderId}" + ApiPaths.CANCEL)
	public PurchaseOrderDto cancel(@AuthenticationPrincipal Jwt jwt, @PathVariable String purchaseOrderId,
			@Valid @RequestBody ReasonRequest request) {
		return service.cancel(CurrentEmployee.from(jwt), purchaseOrderId, request.reason());
	}

	@RequiresPermission(PURCHASE_ORDER_MANAGE)
	@PostMapping(ApiPaths.PURCHASE_ORDERS + "/{purchaseOrderId}" + ApiPaths.CLOSE)
	public PurchaseOrderDto close(@AuthenticationPrincipal Jwt jwt, @PathVariable String purchaseOrderId,
			@Valid @RequestBody ReasonRequest request) {
		return service.close(CurrentEmployee.from(jwt), purchaseOrderId, request.reason());
	}
}
