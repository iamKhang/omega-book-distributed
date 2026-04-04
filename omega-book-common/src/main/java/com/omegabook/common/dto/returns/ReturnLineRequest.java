package com.omegabook.common.dto.returns;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;

/**
 * Một sản phẩm khách mang trả.
 *
 * @param restockQuantity số lượng còn nguyên vẹn, được nhập lại kho khi đơn được xác nhận
 *                        (phần còn lại coi là hàng lỗi)
 */
public record ReturnLineRequest(@NotBlank(message = "Thiếu mã sản phẩm") String productId,
		@Positive(message = "Số lượng trả phải lớn hơn 0") int quantity,
		@Min(value = 0, message = "Số lượng nhập lại kho không được âm") int restockQuantity) {
}
