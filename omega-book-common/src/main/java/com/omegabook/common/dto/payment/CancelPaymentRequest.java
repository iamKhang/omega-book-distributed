package com.omegabook.common.dto.payment;

import jakarta.validation.constraints.Size;

/** Huỷ mã đang chờ; {@code reason} ghi vào nhật ký (có thể trống). */
public record CancelPaymentRequest(@Size(max = 200, message = "Lí do tối đa 200 kí tự") String reason) {
}
