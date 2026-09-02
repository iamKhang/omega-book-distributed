package com.omegabook.server.returns;

import static com.omegabook.common.enums.Permission.*;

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
import com.omegabook.common.dto.returns.CompleteRefundRequest;
import com.omegabook.common.dto.returns.RefundDto;
import com.omegabook.common.enums.RefundStatus;
import com.omegabook.server.auth.CurrentEmployee;
import com.omegabook.server.common.Paging;
import com.omegabook.server.access.RequiresPermission;

import jakarta.validation.Valid;

/** Chỉ kế toán (xem {@code SecurityConfig}). */
@RestController
public class RefundController {

	private final RefundService refundService;

	public RefundController(RefundService refundService) {
		this.refundService = refundService;
	}

	@RequiresPermission(REFUND_PROCESS)
	@GetMapping(ApiPaths.REFUNDS)
	public PageResponse<RefundDto> search(@RequestParam(required = false) RefundStatus status,
			@RequestParam(defaultValue = "0") int page,
			@RequestParam(defaultValue = "" + Paging.DEFAULT_SIZE) int size) {
		return refundService.search(status, page, size);
	}

	@RequiresPermission(REFUND_PROCESS)
	@PostMapping(ApiPaths.REFUNDS + "/{returnOrderId}" + ApiPaths.COMPLETE)
	public RefundDto complete(@AuthenticationPrincipal Jwt jwt, @PathVariable String returnOrderId,
			@Valid @RequestBody CompleteRefundRequest request) {
		return refundService.complete(CurrentEmployee.from(jwt), returnOrderId, request);
	}

	/** Gửi lại lệnh hoàn qua ví MoMo bị lỗi (hoá đơn trả bằng MoMo). */
	@RequiresPermission(REFUND_PROCESS)
	@PostMapping(ApiPaths.REFUNDS + "/{returnOrderId}" + ApiPaths.GATEWAY_RETRY)
	public RefundDto retryGateway(@AuthenticationPrincipal Jwt jwt, @PathVariable String returnOrderId) {
		refundService.retryGateway(CurrentEmployee.from(jwt), returnOrderId);
		return refundService.detail(returnOrderId);
	}
}
