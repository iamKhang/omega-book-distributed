package com.omegabook.common.dto.cash;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Thêm, sửa quầy thu ngân. Khi sửa, {@code storeId} phải là cửa hàng hiện tại của quầy. */
public record RegisterRequest(@NotBlank(message = "Vui lòng chọn cửa hàng") String storeId,
		@NotBlank(message = "Vui lòng nhập tên quầy") @Size(max = 100, message = "Tên quầy tối đa 100 kí tự") String name,
		boolean active) {
}
