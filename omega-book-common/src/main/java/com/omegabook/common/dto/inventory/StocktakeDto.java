package com.omegabook.common.dto.inventory;

import com.omegabook.common.enums.StocktakeStatus;
import java.time.LocalDateTime;
import java.util.List;

/** Phiếu kiểm kê; {@code lines} rỗng trong danh sách. */
public record StocktakeDto(String stocktakeId, StocktakeStatus status, String storeId, String storeName,
		String scope, LocalDateTime createdAt, String createdByName, LocalDateTime closedAt, String closedByName,
		String note, int lineCount, int countedCount, int surplusQuantity, int shortageQuantity, double surplusValue,
		double shortageValue, List<StocktakeLineDto> lines) {
}
