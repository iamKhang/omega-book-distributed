package com.omegabook.common.dto.voucher;

import java.time.LocalDateTime;
import java.util.List;

import com.omegabook.common.enums.VoucherBatchStatus;

/**
 * Một dòng trong danh sách đợt phát hành voucher.
 *
 * @param storeNames tên các cửa hàng áp dụng; rỗng khi {@code allStores}
 */
public record VoucherBatchSummaryDto(VoucherBatchDto batch, VoucherBatchStatus status, boolean allStores,
		List<String> storeNames, VoucherCodeCounts counts, LocalDateTime createdAt, String createdByName) {
}
