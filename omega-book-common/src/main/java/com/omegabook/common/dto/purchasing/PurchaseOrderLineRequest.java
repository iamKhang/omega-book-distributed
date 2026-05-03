package com.omegabook.common.dto.purchasing;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;

/**
 * Một dòng đơn đặt hàng.
 * <p>
 * Giá nhập: nếu có {@code discountPercent} thì giá nhập = giá bán (giá bìa) x (1 - chiết khấu), làm tròn đến
 * đồng; nếu không thì dùng {@code unitCost}.
 */
public record PurchaseOrderLineRequest(@NotBlank(message = "Thiếu mã sản phẩm") String productId,
		@NotNull(message = "Chưa nhập số lượng") @Positive(message = "Số lượng phải lớn hơn 0") Integer quantity,
		@PositiveOrZero(message = "Giá nhập phải lớn hơn hoặc bằng 0") Double unitCost,
		@DecimalMin(value = "0", message = "Chiết khấu phải từ 0 đến 100%") @DecimalMax(value = "100", message = "Chiết khấu phải từ 0 đến 100%") Double discountPercent) {
}
