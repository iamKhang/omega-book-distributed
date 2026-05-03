package com.omegabook.common.dto.inventory;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

/**
 * Số đếm được của một sản phẩm.
 *
 * @param countedQuantity {@code null} để xoá số đã nhập
 * @param reason          nguyên nhân chênh lệch, bắt buộc khi cân bằng nếu số đếm khác tồn lúc đếm
 */
public record CountLine(@NotBlank(message = "Thiếu mã sản phẩm") String productId,
		@PositiveOrZero(message = "Số đếm được phải lớn hơn hoặc bằng 0") Integer countedQuantity,
		@Size(max = 500, message = "Nguyên nhân tối đa 500 kí tự") String reason) {
}
