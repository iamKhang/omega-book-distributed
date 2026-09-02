package com.omegabook.server.payments;

import java.time.LocalDate;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.omegabook.common.api.ApiPaths;
import com.omegabook.common.dto.common.PageResponse;
import com.omegabook.common.dto.payment.GatewayRefundRequest;
import com.omegabook.common.dto.payment.PaymentTransactionDetailDto;
import com.omegabook.common.dto.payment.PaymentTransactionDto;
import com.omegabook.common.dto.payment.ResolvePaymentRequest;
import com.omegabook.common.enums.PaymentAttemptStatus;
import com.omegabook.common.enums.PaymentProvider;
import com.omegabook.common.enums.Permission;
import com.omegabook.server.access.RequiresPermission;
import com.omegabook.server.auth.CurrentEmployee;
import com.omegabook.server.common.Paging;

import jakarta.validation.Valid;

/** Đối soát thanh toán chuyển khoản, ví điện tử. */
@RestController
@RequiresPermission(Permission.PAYMENT_RECONCILE)
public class PaymentTransactionController {

	private final PaymentReconciliationService service;

	public PaymentTransactionController(PaymentReconciliationService service) {
		this.service = service;
	}

	@GetMapping(ApiPaths.PAYMENT_TRANSACTIONS)
	public PageResponse<PaymentTransactionDto> search(@AuthenticationPrincipal Jwt jwt,
			@RequestParam(required = false) String storeId, @RequestParam(required = false) PaymentProvider provider,
			@RequestParam(required = false) PaymentAttemptStatus status,
			@RequestParam(defaultValue = "false") boolean issuesOnly,
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
			@RequestParam(defaultValue = "0") int page,
			@RequestParam(defaultValue = "" + Paging.DEFAULT_SIZE) int size) {
		return service.search(CurrentEmployee.from(jwt), storeId, provider, status, issuesOnly, from, to, page, size);
	}

	@GetMapping(ApiPaths.PAYMENT_TRANSACTIONS + "/{attemptId}")
	public PaymentTransactionDetailDto detail(@AuthenticationPrincipal Jwt jwt, @PathVariable String attemptId) {
		return service.detail(CurrentEmployee.from(jwt), attemptId);
	}

	@PostMapping(ApiPaths.PAYMENT_TRANSACTIONS + "/{attemptId}" + ApiPaths.RESOLVE)
	public PaymentTransactionDetailDto resolve(@AuthenticationPrincipal Jwt jwt, @PathVariable String attemptId,
			@Valid @RequestBody ResolvePaymentRequest request) {
		return service.resolve(CurrentEmployee.from(jwt), attemptId, request.note());
	}

	@PostMapping(ApiPaths.PAYMENT_TRANSACTIONS + "/{attemptId}" + ApiPaths.RECHECK)
	public PaymentTransactionDetailDto recheck(@AuthenticationPrincipal Jwt jwt, @PathVariable String attemptId) {
		return service.recheck(CurrentEmployee.from(jwt), attemptId);
	}

	@PostMapping(ApiPaths.PAYMENT_TRANSACTIONS + "/{attemptId}" + ApiPaths.GATEWAY_REFUND)
	public PaymentTransactionDetailDto refund(@AuthenticationPrincipal Jwt jwt, @PathVariable String attemptId,
			@Valid @RequestBody GatewayRefundRequest request) {
		return service.refund(CurrentEmployee.from(jwt), attemptId, request.reason());
	}
}
