package com.omegabook.common.dto.inventory;

import com.omegabook.common.enums.ProductKind;
import jakarta.validation.constraints.Size;
import java.util.List;

/**
 * Mở phiếu kiểm kê tại cửa hàng của người gọi.
 * <p>
 * Phạm vi: các sản phẩm trong {@code productIds} nếu có; nếu không thì mọi sản phẩm thuộc {@code kind};
 * nếu cả hai đều trống thì toàn bộ sản phẩm.
 */
public record StocktakeRequest(ProductKind kind, List<String> productIds,
		@Size(max = 1000, message = "Ghi chú tối đa 1000 kí tự") String note) {

	public StocktakeRequest {
		productIds = productIds == null ? List.of() : productIds;
	}
}
