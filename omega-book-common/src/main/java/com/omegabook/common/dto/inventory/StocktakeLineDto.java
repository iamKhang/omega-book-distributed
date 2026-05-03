package com.omegabook.common.dto.inventory;

import java.time.LocalDateTime;

/**
 * Một dòng kiểm kê.
 *
 * @param systemQuantity  tồn hệ thống lúc nhập số đếm; {@code null} khi chưa đếm
 * @param difference      số đếm - tồn lúc đếm; {@code null} khi chưa đếm
 * @param differenceValue chênh lệch x giá vốn
 */
public record StocktakeLineDto(String productId, String productName, Integer systemQuantity, Integer countedQuantity,
		Integer difference, String reason, double costPrice, double differenceValue, LocalDateTime countedAt,
		String countedByName) {
}
