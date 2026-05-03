package com.omegabook.common.dto.purchasing;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import java.util.List;

/**
 * Nhận hàng theo một đơn đặt hàng.
 *
 * @param supplierDocument số phiếu giao hàng / hoá đơn của nhà cung cấp
 */
public record GoodsReceiptRequest(@NotBlank(message = "Chưa chọn đơn đặt hàng") String purchaseOrderId,
		@Size(max = 100, message = "Số chứng từ tối đa 100 kí tự") String supplierDocument,
		@Size(max = 1000, message = "Ghi chú tối đa 1000 kí tự") String note,
		@NotEmpty(message = "Chưa nhập số lượng nhận") List<@Valid ReceiptLineRequest> lines) {
}
