package com.omegabook.common.dto.voucher;

import java.util.List;

import jakarta.validation.constraints.Size;

/**
 * In phiếu voucher (PDF) của một đợt.
 *
 * @param codeIds các mã cần in; bỏ trống là mọi mã chưa dùng của đợt. Chỉ in mã chưa phát hành hoặc đã phát hành còn
 *                dùng được.
 */
public record VoucherSheetRequest(@Size(max = 10_000, message = "Mỗi lần in tối đa 10.000 phiếu") List<Long> codeIds) {

	public VoucherSheetRequest {
		codeIds = codeIds == null ? List.of() : List.copyOf(codeIds);
	}
}
