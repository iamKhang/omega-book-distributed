package com.omegabook.common.dto.inventory;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import java.util.List;

/** Xuất huỷ hàng tại cửa hàng của người gọi. */
public record WriteOffRequest(
		@NotBlank(message = "Vui lòng nhập lí do xuất huỷ") @Size(max = 500, message = "Lí do tối đa 500 kí tự") String reason,
		@NotEmpty(message = "Chưa chọn sản phẩm cần xuất huỷ") List<@Valid StockLineRequest> lines) {
}
