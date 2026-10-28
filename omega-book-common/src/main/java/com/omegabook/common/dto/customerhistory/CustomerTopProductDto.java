package com.omegabook.common.dto.customerhistory;

import java.time.LocalDateTime;

/**
 * Một sản phẩm khách hay mua.
 *
 * @param quantity     tổng số lượng đã mua
 * @param amount       tổng thành tiền của các dòng hoá đơn
 * @param billCount    số hoá đơn có sản phẩm này
 * @param lastBoughtAt lần mua gần nhất
 */
public record CustomerTopProductDto(String productId, String name, int quantity, double amount, int billCount,
		LocalDateTime lastBoughtAt) {
}
