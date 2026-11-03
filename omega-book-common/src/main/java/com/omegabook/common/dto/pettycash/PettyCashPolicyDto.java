package com.omegabook.common.dto.pettycash;

import java.util.List;

/**
 * Quy định đang áp dụng khi lập phiếu.
 *
 * @param approvalLimit phiếu chi lớn hơn số này cần quản lí duyệt tại quầy (Cài đặt hệ thống
 *                      {@code PETTY_CASH_APPROVAL_LIMIT})
 * @param canApprove    người đang đăng nhập có quyền duyệt chi tại cửa hàng gốc (không phải nhập mật khẩu quản lí)
 */
public record PettyCashPolicyDto(long approvalLimit, boolean canApprove, List<PettyCashCategoryDto> categories) {

	public PettyCashPolicyDto {
		categories = categories == null ? List.of() : List.copyOf(categories);
	}
}
