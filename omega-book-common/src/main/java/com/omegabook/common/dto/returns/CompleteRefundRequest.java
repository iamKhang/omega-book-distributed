package com.omegabook.common.dto.returns;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** @param reference mã giao dịch chuyển khoản của ngân hàng */
public record CompleteRefundRequest(
		@NotBlank(message = "Vui lòng nhập mã giao dịch chuyển khoản") @Size(max = 100, message = "Mã giao dịch tối đa 100 kí tự") String reference) {
}
