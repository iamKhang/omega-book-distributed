package com.omegabook.server.payments;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.omegabook.common.api.ApiPaths;
import com.omegabook.common.dto.payment.CancelPaymentRequest;
import com.omegabook.common.dto.payment.ManualConfirmRequest;
import com.omegabook.common.dto.payment.PaymentAttemptDto;
import com.omegabook.common.dto.payment.PaymentProviderDto;
import com.omegabook.common.dto.sales.CheckoutRequest;
import com.omegabook.common.enums.Permission;
import com.omegabook.server.access.AnyEmployee;
import com.omegabook.server.access.RequiresPermission;
import com.omegabook.server.auth.CurrentEmployee;

import jakarta.validation.Valid;

/** Thanh toán qua cổng tại quầy (xem {@link PaymentAttemptService}). */
@RestController
public class PaymentAttemptController {

	private final PaymentAttemptService service;

	public PaymentAttemptController(PaymentAttemptService service) {
		this.service = service;
	}

	/** Cổng nào đã cấu hình (không kèm khoá). */
	@AnyEmployee
	@GetMapping(ApiPaths.PAYMENT_PROVIDERS)
	public List<PaymentProviderDto> providers() {
		return service.providers();
	}

	@RequiresPermission(Permission.SALE_CREATE)
	@PostMapping(ApiPaths.PAYMENT_ATTEMPTS)
	@ResponseStatus(HttpStatus.CREATED)
	public PaymentAttemptDto start(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody CheckoutRequest request) {
		return service.start(CurrentEmployee.from(jwt), request);
	}

	@RequiresPermission({ Permission.SALE_CREATE, Permission.PAYMENT_RECONCILE })
	@GetMapping(ApiPaths.PAYMENT_ATTEMPTS + "/{attemptId}")
	public PaymentAttemptDto get(@AuthenticationPrincipal Jwt jwt, @PathVariable String attemptId) {
		return service.get(CurrentEmployee.from(jwt), attemptId);
	}

	@RequiresPermission({ Permission.SALE_CREATE, Permission.PAYMENT_RECONCILE })
	@PostMapping(ApiPaths.PAYMENT_ATTEMPTS + "/{attemptId}" + ApiPaths.CANCEL)
	public PaymentAttemptDto cancel(@AuthenticationPrincipal Jwt jwt, @PathVariable String attemptId,
			@Valid @RequestBody(required = false) CancelPaymentRequest request) {
		return service.cancel(CurrentEmployee.from(jwt), attemptId, request);
	}

	/** Thu ngân có quyền tự xác nhận, hoặc người có quyền nhập mật khẩu tại quầy ({@code approver}). */
	@RequiresPermission({ Permission.SALE_CREATE, Permission.PAYMENT_MANUAL_CONFIRM })
	@PostMapping(ApiPaths.PAYMENT_ATTEMPTS + "/{attemptId}" + ApiPaths.MANUAL_CONFIRM)
	public PaymentAttemptDto manualConfirm(@AuthenticationPrincipal Jwt jwt, @PathVariable String attemptId,
			@Valid @RequestBody ManualConfirmRequest request) {
		return service.manualConfirm(CurrentEmployee.from(jwt), attemptId, request);
	}
}
