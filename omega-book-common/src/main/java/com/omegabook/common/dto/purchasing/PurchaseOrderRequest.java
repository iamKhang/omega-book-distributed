package com.omegabook.common.dto.purchasing;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import java.util.List;

/** Lập hoặc sửa đơn đặt hàng nháp; cửa hàng nhận là cửa hàng của người lập. */
public record PurchaseOrderRequest(@NotBlank(message = "Chưa chọn nhà cung cấp") String supplierId,
		@Size(max = 1000, message = "Ghi chú tối đa 1000 kí tự") String note,
		@NotEmpty(message = "Chưa chọn sản phẩm cần đặt") List<@Valid PurchaseOrderLineRequest> lines) {
}
