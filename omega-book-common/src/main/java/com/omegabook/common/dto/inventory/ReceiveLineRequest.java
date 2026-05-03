package com.omegabook.common.dto.inventory;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

/**
 * Số thực nhận của một dòng chuyển kho.
 *
 * @param note bắt buộc khi nhận thiếu (lí do hao hụt)
 */
public record ReceiveLineRequest(@NotBlank(message = "Thiếu mã sản phẩm") String productId,
		@NotNull(message = "Chưa nhập số thực nhận") @PositiveOrZero(message = "Số thực nhận phải lớn hơn hoặc bằng 0") Integer receivedQuantity,
		@Size(max = 500, message = "Ghi chú tối đa 500 kí tự") String note) {
}
