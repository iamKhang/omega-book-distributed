package com.omegabook.server.vouchers;

import static com.omegabook.common.enums.Permission.VOUCHER_MANAGE;

import java.util.List;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.omegabook.common.api.ApiPaths;
import com.omegabook.common.dto.voucher.UnlockVoucherEntryRequest;
import com.omegabook.common.dto.voucher.VoucherEntryLockDto;
import com.omegabook.common.dto.voucher.VoucherLookupDto;
import com.omegabook.common.dto.voucher.VoucherUnlockResult;
import com.omegabook.server.access.RequiresPermission;
import com.omegabook.server.auth.CurrentEmployee;

import jakarta.validation.Valid;

/** Tra một mã voucher; nhân viên bị khoá ô voucher (nhập sai nhiều lần) và mở khoá. */
@RestController
public class VoucherCodeController {

	private final VoucherCodeService codeService;
	private final VoucherGuard guard;

	public VoucherCodeController(VoucherCodeService codeService, VoucherGuard guard) {
		this.codeService = codeService;
		this.guard = guard;
	}

	@RequiresPermission(VOUCHER_MANAGE)
	@GetMapping(ApiPaths.VOUCHER_CODES + "/{code}")
	public VoucherLookupDto lookup(@AuthenticationPrincipal Jwt jwt, @PathVariable String code) {
		return codeService.lookup(CurrentEmployee.from(jwt), code);
	}

	@RequiresPermission(VOUCHER_MANAGE)
	@PostMapping(ApiPaths.VOUCHER_CODES_UNLOCK)
	public VoucherUnlockResult unlock(@AuthenticationPrincipal Jwt jwt,
			@Valid @RequestBody UnlockVoucherEntryRequest request) {
		return guard.unlock(CurrentEmployee.from(jwt), request.employeeId());
	}

	/** @param storeId chỉ lấy nhân viên nhập sai tại cửa hàng này */
	@RequiresPermission(VOUCHER_MANAGE)
	@GetMapping(ApiPaths.VOUCHER_ENTRY_LOCKS)
	public List<VoucherEntryLockDto> locks(@AuthenticationPrincipal Jwt jwt,
			@RequestParam(required = false) String storeId) {
		return guard.locks(CurrentEmployee.from(jwt), storeId);
	}
}
