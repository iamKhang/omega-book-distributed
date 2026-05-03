package com.omegabook.common.dto.purchasing;

import com.omegabook.common.dto.inventory.StockLineRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import java.util.List;

/** Trả hàng cho nhà cung cấp từ cửa hàng của người gọi. */
public record SupplierReturnRequest(@NotBlank(message = "Chưa chọn nhà cung cấp") String supplierId,
		@NotBlank(message = "Vui lòng nhập lí do trả hàng") @Size(max = 500, message = "Lí do tối đa 500 kí tự") String reason,
		@NotEmpty(message = "Chưa chọn sản phẩm cần trả") List<@Valid StockLineRequest> lines) {
}
