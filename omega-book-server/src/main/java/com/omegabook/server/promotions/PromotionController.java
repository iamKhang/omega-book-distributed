package com.omegabook.server.promotions;

import static com.omegabook.common.enums.Permission.PROMOTION_MANAGE;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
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
import com.omegabook.common.dto.promotion.PromotionDetailDto;
import com.omegabook.common.dto.promotion.PromotionRequest;
import com.omegabook.common.dto.promotion.PromotionSummaryDto;
import com.omegabook.common.dto.purchasing.ReasonRequest;
import com.omegabook.common.enums.PromotionKind;
import com.omegabook.common.enums.PromotionStatus;
import com.omegabook.server.access.AnyEmployee;
import com.omegabook.server.access.RequiresPermission;
import com.omegabook.server.auth.CurrentEmployee;
import com.omegabook.server.common.Paging;

import jakarta.validation.Valid;

/**
 * Chương trình khuyến mãi. Mọi nhân viên xem được (thu ngân cần biết chương trình đang chạy); tạo, sửa, kích hoạt,
 * dừng, xoá nháp cần quyền quản lí khuyến mãi tại các cửa hàng chương trình áp dụng.
 */
@RestController
public class PromotionController {

	private static final String ONE = ApiPaths.PROMOTIONS + "/{promotionId}";

	private final PromotionService service;

	public PromotionController(PromotionService service) {
		this.service = service;
	}

	@AnyEmployee
	@GetMapping(ApiPaths.PROMOTIONS)
	public PageResponse<PromotionSummaryDto> search(@RequestParam(required = false) String q,
			@RequestParam(required = false) PromotionKind kind, @RequestParam(required = false) PromotionStatus status,
			@RequestParam(required = false) String storeId, @RequestParam(defaultValue = "0") int page,
			@RequestParam(defaultValue = "" + Paging.DEFAULT_SIZE) int size) {
		return service.search(q, kind, status, storeId, page, size);
	}

	@AnyEmployee
	@GetMapping(ONE)
	public PromotionDetailDto get(@PathVariable String promotionId) {
		return service.get(promotionId);
	}

	@RequiresPermission(PROMOTION_MANAGE)
	@PostMapping(ApiPaths.PROMOTIONS)
	@ResponseStatus(HttpStatus.CREATED)
	public PromotionDetailDto create(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody PromotionRequest request) {
		return service.create(CurrentEmployee.from(jwt), request);
	}

	@RequiresPermission(PROMOTION_MANAGE)
	@PutMapping(ONE)
	public PromotionDetailDto update(@AuthenticationPrincipal Jwt jwt, @PathVariable String promotionId,
			@Valid @RequestBody PromotionRequest request) {
		return service.update(CurrentEmployee.from(jwt), promotionId, request);
	}

	@RequiresPermission(PROMOTION_MANAGE)
	@PostMapping(ONE + ApiPaths.ACTIVATE)
	public PromotionDetailDto activate(@AuthenticationPrincipal Jwt jwt, @PathVariable String promotionId) {
		return service.activate(CurrentEmployee.from(jwt), promotionId);
	}

	@RequiresPermission(PROMOTION_MANAGE)
	@PostMapping(ONE + ApiPaths.STOP)
	public PromotionDetailDto stop(@AuthenticationPrincipal Jwt jwt, @PathVariable String promotionId,
			@Valid @RequestBody ReasonRequest request) {
		return service.stop(CurrentEmployee.from(jwt), promotionId, request.reason());
	}

	@RequiresPermission(PROMOTION_MANAGE)
	@DeleteMapping(ONE)
	@ResponseStatus(HttpStatus.NO_CONTENT)
	public void delete(@AuthenticationPrincipal Jwt jwt, @PathVariable String promotionId) {
		service.delete(CurrentEmployee.from(jwt), promotionId);
	}
}
