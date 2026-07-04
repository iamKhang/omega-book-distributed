package com.omegabook.common.dto.promotion;

import java.util.List;

import com.omegabook.common.dto.catalog.PromotionDto;
import com.omegabook.common.enums.PromotionStatus;

/**
 * Một dòng trong danh sách chương trình khuyến mãi.
 *
 * @param storeNames   tên các cửa hàng áp dụng; rỗng khi {@code allStores}
 * @param productCount số sản phẩm (khuyến mãi sản phẩm)
 */
public record PromotionSummaryDto(PromotionDto promotion, PromotionStatus status, boolean allStores,
		List<String> storeNames, int productCount) {
}
