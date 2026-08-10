package com.omegabook.common.dto.voucher;

import jakarta.validation.constraints.NotBlank;

/** Mở khoá ô voucher cho nhân viên đã nhập sai quá nhiều lần. */
public record UnlockVoucherEntryRequest(@NotBlank(message = "Chưa chọn nhân viên") String employeeId) {
}
