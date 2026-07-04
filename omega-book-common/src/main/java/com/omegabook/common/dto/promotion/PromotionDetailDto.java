package com.omegabook.common.dto.promotion;

import java.time.LocalDateTime;
import java.util.List;

import com.omegabook.common.dto.catalog.PromotionDto;
import com.omegabook.common.dto.inventory.StoreDto;
import com.omegabook.common.enums.PromotionStatus;

/**
 * Chương trình khuyến mãi đầy đủ.
 *
 * @param stores   cửa hàng áp dụng; rỗng khi {@code allStores}
 * @param warnings cảnh báo khi chương trình chưa kết thúc (trùng chương trình khác, bán dưới giá vốn)
 * @param history  lịch sử thao tác, mới nhất trước
 */
public record PromotionDetailDto(PromotionDto promotion, String description, PromotionStatus status,
		boolean allStores, List<StoreDto> stores, List<PromotionProductDto> products, LocalDateTime stoppedAt,
		String stoppedByName, String stopReason, List<PromotionWarningDto> warnings, List<PromotionLogDto> history) {
}
