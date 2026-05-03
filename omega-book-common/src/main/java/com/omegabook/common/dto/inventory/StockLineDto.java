package com.omegabook.common.dto.inventory;

import com.omegabook.common.enums.StockBucket;

/** Một dòng hàng trên phiếu xuất (trả nhà cung cấp, xuất huỷ). */
public record StockLineDto(String productId, String productName, StockBucket bucket, int quantity, double unitCost,
		double lineTotal) {
}
