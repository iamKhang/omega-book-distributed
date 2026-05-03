package com.omegabook.common.dto.inventory;

import java.time.LocalDateTime;
import java.util.List;

/** Phiếu xuất huỷ; {@code lines} rỗng trong danh sách. */
public record WriteOffDto(String writeOffId, String storeId, String storeName, LocalDateTime createdAt,
		String employeeName, String reason, double total, List<StockLineDto> lines) {
}
