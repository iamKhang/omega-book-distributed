package com.omegabook.common.dto.payment;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Hoàn qua cổng toàn bộ số tiền còn lại của một giao dịch không thành hoá đơn (tiền tới muộn, sai số tiền...). */
public record GatewayRefundRequest(
		@NotBlank(message = "Vui lòng ghi lí do hoàn tiền") @Size(max = 200, message = "Lí do tối đa 200 kí tự") String reason) {
}
