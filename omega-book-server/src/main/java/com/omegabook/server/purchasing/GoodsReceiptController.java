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

import com.omegabook.common.dto.purchasing.GoodsReceiptDto;
import com.omegabook.common.dto.purchasing.GoodsReceiptRequest;
import com.omegabook.server.access.RequiresPermission;

@RestController
public class GoodsReceiptController {

	private final GoodsReceiptService service;

	public GoodsReceiptController(GoodsReceiptService service) {
		this.service = service;
	}

	@RequiresPermission(GOODS_RECEIPT_VIEW)
	@GetMapping(ApiPaths.GOODS_RECEIPTS)
	public PageResponse<GoodsReceiptDto> search(@AuthenticationPrincipal Jwt jwt,
			@RequestParam(required = false) String q, @RequestParam(required = false) String supplierId,
			@RequestParam(required = false) String storeId,
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
			@RequestParam(defaultValue = "0") int page,
			@RequestParam(defaultValue = "" + Paging.DEFAULT_SIZE) int size) {
		return service.search(CurrentEmployee.from(jwt), q, supplierId, storeId, from, to, page, size);
	}

	@RequiresPermission(GOODS_RECEIPT_VIEW)
	@GetMapping(ApiPaths.GOODS_RECEIPTS + "/{receiptId}")
	public GoodsReceiptDto get(@AuthenticationPrincipal Jwt jwt, @PathVariable String receiptId) {
		return service.get(CurrentEmployee.from(jwt), receiptId);
	}

	@RequiresPermission(GOODS_RECEIPT_CREATE)
	@PostMapping(ApiPaths.GOODS_RECEIPTS)
	@ResponseStatus(HttpStatus.CREATED)
	public GoodsReceiptDto receive(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody GoodsReceiptRequest request) {
		return service.receive(CurrentEmployee.from(jwt), request);
	}
}
