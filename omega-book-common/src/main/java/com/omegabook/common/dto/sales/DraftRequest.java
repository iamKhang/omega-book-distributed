package com.omegabook.common.dto.sales;

import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

/** Lưu tạm giỏ hàng (không giữ khuyến mãi; khuyến mãi được tính lại khi xử lí đơn tạm). */
public record DraftRequest(@NotBlank(message = "Chưa chọn khách hàng") String customerId, @NotNull(message = "Thiếu danh sách sản phẩm") List<@Valid CartItem> items) {
}
