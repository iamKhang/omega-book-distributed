package com.omegabook.server.vouchers;

import static com.omegabook.common.enums.Permission.VOUCHER_EXPORT;
import static com.omegabook.common.enums.Permission.VOUCHER_MANAGE;

import java.util.List;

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
import com.omegabook.common.dto.purchasing.ReasonRequest;
import com.omegabook.common.dto.voucher.CancelCodesRequest;
import com.omegabook.common.dto.voucher.GenerateCodesRequest;
import com.omegabook.common.dto.voucher.ImportCodesRequest;
import com.omegabook.common.dto.voucher.IssueCodesRequest;
import com.omegabook.common.dto.voucher.VoucherBatchDetailDto;
import com.omegabook.common.dto.voucher.VoucherBatchRequest;
import com.omegabook.common.dto.voucher.VoucherBatchSummaryDto;
import com.omegabook.common.dto.voucher.VoucherCodeDto;
import com.omegabook.common.dto.voucher.VoucherCodesResult;
import com.omegabook.common.dto.voucher.VoucherEventDto;
import com.omegabook.common.dto.voucher.VoucherExportDto;
import com.omegabook.common.dto.voucher.VoucherWarningDto;
import com.omegabook.common.enums.VoucherBatchStatus;
import com.omegabook.common.enums.VoucherCodeStatus;
import com.omegabook.server.access.RequiresPermission;
import com.omegabook.server.auth.CurrentEmployee;
import com.omegabook.server.common.Paging;

import jakarta.validation.Valid;

/**
 * Đợt phát hành voucher và mã của đợt. Xem đợt: quyền quản lí hoặc xuất voucher (ở ít nhất một cửa hàng của đợt).
 * Thao tác: quyền quản lí voucher tại mọi cửa hàng của đợt. Xuất toàn bộ mã (không che): quyền xuất voucher tại mọi
 * cửa hàng của đợt.
 */
@RestController
public class VoucherBatchController {

	private static final String ONE = ApiPaths.VOUCHER_BATCHES + "/{batchId}";
	private static final String CODES = ONE + ApiPaths.CODES;

	private final VoucherBatchService batchService;
	private final VoucherCodeService codeService;

	public VoucherBatchController(VoucherBatchService batchService, VoucherCodeService codeService) {
		this.batchService = batchService;
		this.codeService = codeService;
	}

	@RequiresPermission({ VOUCHER_MANAGE, VOUCHER_EXPORT })
	@GetMapping(ApiPaths.VOUCHER_BATCHES)
	public PageResponse<VoucherBatchSummaryDto> search(@AuthenticationPrincipal Jwt jwt,
			@RequestParam(required = false) String q, @RequestParam(required = false) VoucherBatchStatus status,
			@RequestParam(required = false) String storeId, @RequestParam(defaultValue = "0") int page,
			@RequestParam(defaultValue = "" + Paging.DEFAULT_SIZE) int size) {
		return batchService.search(CurrentEmployee.from(jwt), q, status, storeId, page, size);
	}

	@RequiresPermission(VOUCHER_MANAGE)
	@PostMapping(ApiPaths.VOUCHER_BATCHES)
	@ResponseStatus(HttpStatus.CREATED)
	public VoucherBatchDetailDto create(@AuthenticationPrincipal Jwt jwt,
			@Valid @RequestBody VoucherBatchRequest request) {
		return batchService.create(CurrentEmployee.from(jwt), request);
	}

	/** Cảnh báo của điều kiện đang soạn (chưa lưu); không kiểm tra dữ liệu. */
	@RequiresPermission(VOUCHER_MANAGE)
	@PostMapping(ApiPaths.VOUCHER_BATCHES_WARNINGS)
	public List<VoucherWarningDto> warnings(@RequestBody VoucherBatchRequest request) {
		return batchService.warnings(request);
	}

	@RequiresPermission({ VOUCHER_MANAGE, VOUCHER_EXPORT })
	@GetMapping(ONE)
	public VoucherBatchDetailDto get(@AuthenticationPrincipal Jwt jwt, @PathVariable String batchId) {
		return batchService.get(CurrentEmployee.from(jwt), batchId);
	}

	@RequiresPermission(VOUCHER_MANAGE)
	@PutMapping(ONE)
	public VoucherBatchDetailDto update(@AuthenticationPrincipal Jwt jwt, @PathVariable String batchId,
			@Valid @RequestBody VoucherBatchRequest request) {
		return batchService.update(CurrentEmployee.from(jwt), batchId, request);
	}

	@RequiresPermission(VOUCHER_MANAGE)
	@DeleteMapping(ONE)
	@ResponseStatus(HttpStatus.NO_CONTENT)
	public void delete(@AuthenticationPrincipal Jwt jwt, @PathVariable String batchId) {
		batchService.delete(CurrentEmployee.from(jwt), batchId);
	}

	@RequiresPermission(VOUCHER_MANAGE)
	@PostMapping(ONE + ApiPaths.ACTIVATE)
	public VoucherBatchDetailDto activate(@AuthenticationPrincipal Jwt jwt, @PathVariable String batchId) {
		return batchService.activate(CurrentEmployee.from(jwt), batchId);
	}

	@RequiresPermission(VOUCHER_MANAGE)
	@PostMapping(ONE + ApiPaths.STOP)
	public VoucherBatchDetailDto stop(@AuthenticationPrincipal Jwt jwt, @PathVariable String batchId,
			@Valid @RequestBody ReasonRequest request) {
		return batchService.stop(CurrentEmployee.from(jwt), batchId, request.reason());
	}

	@RequiresPermission({ VOUCHER_MANAGE, VOUCHER_EXPORT })
	@GetMapping(ONE + ApiPaths.EVENTS)
	public PageResponse<VoucherEventDto> events(@AuthenticationPrincipal Jwt jwt, @PathVariable String batchId,
			@RequestParam(defaultValue = "0") int page,
			@RequestParam(defaultValue = "" + Paging.DEFAULT_SIZE) int size) {
		return batchService.events(CurrentEmployee.from(jwt), batchId, page, size);
	}

	// ---------------------------------------------------------------- mã của đợt

	@RequiresPermission({ VOUCHER_MANAGE, VOUCHER_EXPORT })
	@GetMapping(CODES)
	public PageResponse<VoucherCodeDto> codes(@AuthenticationPrincipal Jwt jwt, @PathVariable String batchId,
			@RequestParam(required = false) VoucherCodeStatus status, @RequestParam(required = false) String q,
			@RequestParam(defaultValue = "0") int page,
			@RequestParam(defaultValue = "" + Paging.DEFAULT_SIZE) int size) {
		return codeService.codes(CurrentEmployee.from(jwt), batchId, status, q, page, size);
	}

	@RequiresPermission(VOUCHER_MANAGE)
	@PostMapping(CODES + ApiPaths.GENERATE)
	public VoucherCodesResult generate(@AuthenticationPrincipal Jwt jwt, @PathVariable String batchId,
			@Valid @RequestBody GenerateCodesRequest request) {
		return codeService.generate(CurrentEmployee.from(jwt), batchId, request.quantity());
	}

	@RequiresPermission(VOUCHER_MANAGE)
	@PostMapping(CODES + ApiPaths.IMPORT)
	public VoucherCodesResult importCodes(@AuthenticationPrincipal Jwt jwt, @PathVariable String batchId,
			@Valid @RequestBody ImportCodesRequest request) {
		return codeService.importCodes(CurrentEmployee.from(jwt), batchId, request.codes());
	}

	@RequiresPermission(VOUCHER_MANAGE)
	@PostMapping(CODES + ApiPaths.ISSUE)
	public VoucherCodesResult issue(@AuthenticationPrincipal Jwt jwt, @PathVariable String batchId,
			@Valid @RequestBody IssueCodesRequest request) {
		return codeService.issue(CurrentEmployee.from(jwt), batchId, request);
	}

	@RequiresPermission(VOUCHER_MANAGE)
	@PostMapping(CODES + ApiPaths.CANCEL)
	public VoucherCodesResult cancel(@AuthenticationPrincipal Jwt jwt, @PathVariable String batchId,
			@Valid @RequestBody CancelCodesRequest request) {
		return codeService.cancel(CurrentEmployee.from(jwt), batchId, request);
	}

	@RequiresPermission(VOUCHER_EXPORT)
	@GetMapping(CODES + ApiPaths.EXPORT)
	public VoucherExportDto export(@AuthenticationPrincipal Jwt jwt, @PathVariable String batchId) {
		return codeService.export(CurrentEmployee.from(jwt), batchId);
	}
}
