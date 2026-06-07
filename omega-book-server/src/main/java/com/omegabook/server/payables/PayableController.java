package com.omegabook.server.payables;

import static com.omegabook.common.enums.Permission.*;

import java.util.List;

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

import com.omegabook.common.dto.payables.SupplierBalanceDto;
import com.omegabook.common.dto.payables.SupplierPaymentRequest;
import com.omegabook.common.dto.payables.SupplierTransactionDto;
import com.omegabook.server.access.RequiresPermission;

@RestController
public class PayableController {

	private final PayableService service;

	public PayableController(PayableService service) {
		this.service = service;
	}

	@RequiresPermission(PAYABLE_VIEW)
	@GetMapping(ApiPaths.PAYABLES)
	public List<SupplierBalanceDto> balances(@RequestParam(required = false) String q,
			@RequestParam(defaultValue = "false") boolean outstandingOnly) {
		return service.balances(q, outstandingOnly);
	}

	@RequiresPermission(PAYABLE_VIEW)
	@GetMapping(ApiPaths.PAYABLES + "/{supplierId}")
	public SupplierBalanceDto balance(@PathVariable String supplierId) {
		return service.balance(supplierId);
	}

	@RequiresPermission(PAYABLE_VIEW)
	@GetMapping(ApiPaths.PAYABLES + "/{supplierId}" + ApiPaths.TRANSACTIONS)
	public PageResponse<SupplierTransactionDto> transactions(@PathVariable String supplierId,
			@RequestParam(defaultValue = "0") int page,
			@RequestParam(defaultValue = "" + Paging.DEFAULT_SIZE) int size) {
		return service.transactions(supplierId, page, size);
	}

	@RequiresPermission(PAYABLE_PAY)
	@PostMapping(ApiPaths.PAYABLES + "/{supplierId}" + ApiPaths.PAYMENTS)
	@ResponseStatus(HttpStatus.CREATED)
	public SupplierTransactionDto pay(@AuthenticationPrincipal Jwt jwt, @PathVariable String supplierId,
			@Valid @RequestBody SupplierPaymentRequest request) {
		return service.pay(CurrentEmployee.from(jwt), supplierId, request);
	}
}
