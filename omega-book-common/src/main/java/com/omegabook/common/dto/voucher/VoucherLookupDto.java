package com.omegabook.common.dto.voucher;

import java.util.List;

/**
 * Tra một mã: trạng thái, đợt, các lần dùng và toàn bộ lịch sử.
 *
 * @param code        mã đầy đủ (người tra đã gõ đúng mã)
 * @param redemptions các lần dùng, cũ trước
 * @param history     lịch sử của mã, cũ trước: tạo (sinh, nhập), phát hành, dùng, khôi phục, huỷ
 */
public record VoucherLookupDto(VoucherCodeDto code, VoucherBatchDetailDto batch,
		List<VoucherRedemptionDto> redemptions, List<VoucherEventDto> history) {
}
