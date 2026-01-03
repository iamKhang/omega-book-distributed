package com.omegabook.common.dto.sales;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;

public record CartItem(@NotBlank(message = "Thiếu mã sản phẩm") String productId, @Positive(message = "Số lượng phải lớn hơn 0") int quantity) {
}
