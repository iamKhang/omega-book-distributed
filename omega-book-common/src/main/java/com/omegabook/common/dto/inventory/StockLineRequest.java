package com.omegabook.common.dto.inventory;

import com.omegabook.common.enums.StockBucket;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

/**
 * Một dòng hàng trên phiếu xuất (trả nhà cung cấp, xuất huỷ, chuyển kho).
 *
 * @param bucket lấy từ tồn nào; mặc định hàng bán được
 */
public record StockLineRequest(@NotBlank(message = "Thiếu mã sản phẩm") String productId,
		@NotNull(message = "Chưa nhập số lượng") @Positive(message = "Số lượng phải lớn hơn 0") Integer quantity,
		StockBucket bucket) {

	public StockLineRequest {
		bucket = bucket == null ? StockBucket.SELLABLE : bucket;
	}
}
