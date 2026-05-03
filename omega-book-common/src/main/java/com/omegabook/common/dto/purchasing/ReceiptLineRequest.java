package com.omegabook.common.dto.purchasing;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

/**
 * Một dòng phiếu nhập kho.
 *
 * @param acceptedQuantity số nhận đạt, được nhập kho
 * @param rejectedQuantity số hỏng/thiếu so với phiếu giao của nhà cung cấp, không nhập kho
 * @param note             ghi chú biên bản chênh lệch, bắt buộc khi có {@code rejectedQuantity}
 */
public record ReceiptLineRequest(@NotBlank(message = "Thiếu mã sản phẩm") String productId,
		@NotNull(message = "Chưa nhập số nhận đạt") @PositiveOrZero(message = "Số nhận đạt phải lớn hơn hoặc bằng 0") Integer acceptedQuantity,
		@PositiveOrZero(message = "Số hỏng/thiếu phải lớn hơn hoặc bằng 0") Integer rejectedQuantity,
		@Size(max = 500, message = "Ghi chú tối đa 500 kí tự") String note) {

	public ReceiptLineRequest {
		rejectedQuantity = rejectedQuantity == null ? 0 : rejectedQuantity;
	}
}
