package com.omegabook.common.dto.inventory;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import java.util.List;

/** Lập phiếu chuyển kho từ cửa hàng của người gọi sang cửa hàng khác (xuất đi ngay). */
public record TransferRequest(@NotBlank(message = "Chưa chọn cửa hàng nhận") String toStoreId,
		@Size(max = 1000, message = "Ghi chú tối đa 1000 kí tự") String note,
		@NotEmpty(message = "Chưa chọn sản phẩm cần chuyển") List<@Valid StockLineRequest> lines) {
}
