package com.omegabook.common.dto.payment;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Đánh dấu đã xử lí vấn đề của một giao dịch cổng.
 *
 * @param note bắt buộc: đã làm gì (ví dụ "Đã chuyển khoản trả khách 120.000đ, mã FT123")
 */
public record ResolvePaymentRequest(
		@NotBlank(message = "Vui lòng ghi cách đã xử lí") @Size(max = 500, message = "Ghi chú tối đa 500 kí tự") String note) {
}
