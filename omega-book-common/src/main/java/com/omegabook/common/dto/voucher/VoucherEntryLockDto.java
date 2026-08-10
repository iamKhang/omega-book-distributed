package com.omegabook.common.dto.voucher;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Nhân viên có lần nhập sai mã voucher trong khoảng thời gian đếm (mặc định 10 phút) chưa được mở khoá.
 *
 * @param storeId        cửa hàng gốc của nhân viên
 * @param failedAttempts số lần nhập sai đang tính
 * @param locked         đang bị khoá (đủ số lần sai cho phép, mặc định 5)
 * @param lockedUntil    khoá tự hết lúc này nếu không ai mở khoá; {@code null} khi không bị khoá
 * @param attempts       các lần nhập sai đang tính, mới nhất trước
 */
public record VoucherEntryLockDto(String employeeId, String employeeName, String storeId, int failedAttempts,
		boolean locked, LocalDateTime lockedUntil, List<VoucherFailedAttemptDto> attempts) {
}
