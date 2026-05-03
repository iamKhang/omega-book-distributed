package com.omegabook.common.dto.purchasing;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Lí do khi huỷ hoặc đóng một chứng từ. */
public record ReasonRequest(
		@NotBlank(message = "Vui lòng nhập lí do") @Size(max = 500, message = "Lí do tối đa 500 kí tự") String reason) {
}
