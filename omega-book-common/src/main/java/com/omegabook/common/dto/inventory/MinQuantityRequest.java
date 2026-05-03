package com.omegabook.common.dto.inventory;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;

/** Đặt tồn tối thiểu của một sản phẩm tại cửa hàng của người gọi. */
public record MinQuantityRequest(
		@NotNull(message = "Chưa nhập tồn tối thiểu") @PositiveOrZero(message = "Tồn tối thiểu phải lớn hơn hoặc bằng 0") @Max(value = 100000, message = "Tồn tối thiểu quá lớn") Integer minQuantity) {
}
