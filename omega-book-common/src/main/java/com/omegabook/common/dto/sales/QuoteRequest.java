package com.omegabook.common.dto.sales;

import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

/**
 * Yêu cầu tính tiền giỏ hàng. Server tự tính giá, giảm giá sản phẩm và khuyến mãi hóa đơn.
 *
 * @param promotionId khuyến mãi hóa đơn muốn áp dụng; {@code null} để server tự chọn khuyến mãi tốt nhất
 */
public record QuoteRequest(@NotBlank(message = "Chưa chọn khách hàng") String customerId, @NotNull(message = "Thiếu danh sách sản phẩm") List<@Valid CartItem> items, String promotionId) {
}
