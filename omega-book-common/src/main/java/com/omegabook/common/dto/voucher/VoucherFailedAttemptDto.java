package com.omegabook.common.dto.voucher;

import java.time.LocalDateTime;

import com.omegabook.common.enums.VoucherRejectReason;

/** Một lần nhập mã voucher sai (chuỗi đã nhập, tối đa 40 kí tự). */
public record VoucherFailedAttemptDto(LocalDateTime at, String storeId, String input, VoucherRejectReason reason) {
}
