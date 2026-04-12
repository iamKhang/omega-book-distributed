package com.omegabook.server.sales;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.omegabook.common.api.ApiPaths;
import com.omegabook.common.dto.sales.BillDto;
import com.omegabook.common.dto.sales.CheckoutRequest;
import com.omegabook.common.dto.sales.QuoteRequest;
import com.omegabook.common.dto.sales.QuoteResponse;
import com.omegabook.server.auth.CurrentEmployee;

import jakarta.validation.Valid;

@RestController
public class SalesController {

	private final SalesService salesService;

	public SalesController(SalesService salesService) {
		this.salesService = salesService;
	}

	@PostMapping(ApiPaths.SALES_QUOTE)
	public QuoteResponse quote(@Valid @RequestBody QuoteRequest request) {
		return salesService.quote(request);
	}

	@PostMapping(ApiPaths.SALES_CHECKOUT)
	@ResponseStatus(HttpStatus.CREATED)
	public BillDto checkout(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody CheckoutRequest request) {
		return salesService.checkout(CurrentEmployee.from(jwt), request);
	}
}
