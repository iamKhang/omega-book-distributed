package com.omegabook.common.dto.voucher;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

/** Sinh mã ngẫu nhiên cho đợt (nháp hoặc đang chạy). Mỗi đợt tối đa 100.000 mã. */
public record GenerateCodesRequest(
		@Min(value = 1, message = "Số mã phải lớn hơn 0") @Max(value = 10_000, message = "Mỗi lần sinh tối đa 10.000 mã") int quantity) {
}
