package com.omegabook.server.sales;

import java.util.List;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.omegabook.common.api.ApiPaths;
import com.omegabook.common.dto.sales.BillDto;
import com.omegabook.common.dto.sales.CheckoutRequest;
import com.omegabook.common.dto.sales.DraftDto;
import com.omegabook.common.dto.sales.DraftRequest;
import com.omegabook.common.dto.sales.DraftSummaryDto;
import com.omegabook.common.dto.sales.QuoteRequest;
import com.omegabook.common.dto.sales.QuoteResponse;
import com.omegabook.server.auth.CurrentEmployee;
import com.omegabook.common.enums.Permission;
import com.omegabook.server.access.RequiresPermission;

import jakarta.validation.Valid;

@RestController
@RequiresPermission(Permission.SALE_CREATE)
public class SalesController {

	private final SalesService salesService;
	private final DraftService draftService;

	public SalesController(SalesService salesService, DraftService draftService) {
		this.salesService = salesService;
		this.draftService = draftService;
	}

	@PostMapping(ApiPaths.SALES_QUOTE)
	public QuoteResponse quote(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody QuoteRequest request) {
		return salesService.quote(CurrentEmployee.from(jwt), request);
	}

	@PostMapping(ApiPaths.SALES_CHECKOUT)
	@ResponseStatus(HttpStatus.CREATED)
	public BillDto checkout(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody CheckoutRequest request) {
		return salesService.checkout(CurrentEmployee.from(jwt), request);
	}

	@GetMapping(ApiPaths.SALES_DRAFTS)
	public List<DraftSummaryDto> drafts(@AuthenticationPrincipal Jwt jwt) {
		return draftService.list(CurrentEmployee.from(jwt));
	}

	@PostMapping(ApiPaths.SALES_DRAFTS)
	@ResponseStatus(HttpStatus.CREATED)
	public DraftDto createDraft(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody DraftRequest request) {
		return draftService.create(CurrentEmployee.from(jwt), request);
	}

	@GetMapping(ApiPaths.SALES_DRAFTS + "/{draftId}")
	public DraftDto draft(@AuthenticationPrincipal Jwt jwt, @PathVariable String draftId) {
		return draftService.get(CurrentEmployee.from(jwt), draftId);
	}

	@PutMapping(ApiPaths.SALES_DRAFTS + "/{draftId}")
	public DraftDto updateDraft(@AuthenticationPrincipal Jwt jwt, @PathVariable String draftId,
			@Valid @RequestBody DraftRequest request) {
		return draftService.update(CurrentEmployee.from(jwt), draftId, request);
	}

	@DeleteMapping(ApiPaths.SALES_DRAFTS + "/{draftId}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	public void deleteDraft(@AuthenticationPrincipal Jwt jwt, @PathVariable String draftId) {
		draftService.delete(CurrentEmployee.from(jwt), draftId);
	}

	/** Xóa toàn bộ đơn tạm của chính người gọi. */
	@DeleteMapping(ApiPaths.SALES_DRAFTS_MINE)
	public Map<String, Integer> deleteMyDrafts(@AuthenticationPrincipal Jwt jwt) {
		return Map.of("deleted", draftService.deleteMine(CurrentEmployee.from(jwt)));
	}
}
