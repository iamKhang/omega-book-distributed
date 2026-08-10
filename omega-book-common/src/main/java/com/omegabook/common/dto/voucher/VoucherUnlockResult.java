package com.omegabook.common.dto.voucher;

/** @param clearedAttempts số lần nhập sai được xoá khỏi bộ đếm */
public record VoucherUnlockResult(String employeeId, String employeeName, int clearedAttempts) {
}
