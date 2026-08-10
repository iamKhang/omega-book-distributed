package com.omegabook.common.dto.voucher;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Toàn bộ mã (không che) của một đợt để xuất Excel hoặc in phiếu, theo thứ tự tạo. Mỗi lần lấy được ghi vào nhật ký.
 *
 * @param batch đợt, gồm điều kiện dùng để in lên phiếu
 */
public record VoucherExportDto(VoucherBatchDetailDto batch, List<VoucherCodeDto> codes, LocalDateTime exportedAt) {
}
