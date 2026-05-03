package com.omegabook.common.dto.inventory;



/**
 * Một dòng báo cáo nhập - xuất - tồn (hàng bán được) của một sản phẩm tại một cửa hàng trong kỳ.
 *
 * @param closingValue tồn cuối kỳ x giá vốn hiện tại
 */
public record StockSummaryDto(String productId, String productName, int opening, int received, int issued,
		int closing, double costPrice, double closingValue) {
}
