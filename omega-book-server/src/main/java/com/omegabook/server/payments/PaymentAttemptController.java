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

import com.omegabook.server.devices.DeviceService;

import io.swagger.v3.oas.annotations.Operation;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;

/** Thanh toán qua cổng tại quầy (xem {@link PaymentAttemptService}). */
@RestController
public class PaymentAttemptController {

	private final PaymentAttemptService service;
	private final DeviceService devices;

	public PaymentAttemptController(PaymentAttemptService service, DeviceService devices) {
		this.service = service;
		this.devices = devices;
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
	@Operation(summary = "Tạo mã QR PayOS / MoMo cho giỏ hàng", description = "Mã thuộc ca đang mở của quầy. Bản "
			+ "web: quầy là quầy của máy (cookie mã máy), registerId bỏ trống hoặc phải đúng quầy đó.")
	public PaymentAttemptDto start(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody CheckoutRequest request,
			HttpServletRequest http) {
		CurrentEmployee current = CurrentEmployee.from(jwt);
		return service.start(current, request, devices.check(http, current));
	}

	@RequiresPermission({ Permission.SALE_CREATE, Permission.PAYMENT_RECONCILE })
	@GetMapping(ApiPaths.PAYMENT_ATTEMPTS + "/{attemptId}")
	public PaymentAttemptDto get(@AuthenticationPrincipal Jwt jwt, @PathVariable String attemptId,
			HttpServletRequest http) {
		CurrentEmployee current = CurrentEmployee.from(jwt);
		return service.get(current, attemptId, devices.check(http, current));
	}

	@RequiresPermission({ Permission.SALE_CREATE, Permission.PAYMENT_RECONCILE })
	@PostMapping(ApiPaths.PAYMENT_ATTEMPTS + "/{attemptId}" + ApiPaths.CANCEL)
	public PaymentAttemptDto cancel(@AuthenticationPrincipal Jwt jwt, @PathVariable String attemptId,
			@Valid @RequestBody(required = false) CancelPaymentRequest request, HttpServletRequest http) {
		CurrentEmployee current = CurrentEmployee.from(jwt);
		return service.cancel(current, attemptId, request, devices.check(http, current));
	}

	/** Thu ngân có quyền tự xác nhận, hoặc người có quyền nhập mật khẩu tại quầy ({@code approver}). */
	@RequiresPermission({ Permission.SALE_CREATE, Permission.PAYMENT_MANUAL_CONFIRM })
	@PostMapping(ApiPaths.PAYMENT_ATTEMPTS + "/{attemptId}" + ApiPaths.MANUAL_CONFIRM)
	public PaymentAttemptDto manualConfirm(@AuthenticationPrincipal Jwt jwt, @PathVariable String attemptId,
			@Valid @RequestBody ManualConfirmRequest request, HttpServletRequest http) {
		CurrentEmployee current = CurrentEmployee.from(jwt);
		return service.manualConfirm(current, attemptId, request, devices.check(http, current));
	}
}
