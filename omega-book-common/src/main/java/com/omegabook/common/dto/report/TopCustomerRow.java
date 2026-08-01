package com.omegabook.common.dto.report;

import java.time.LocalDateTime;

import com.omegabook.common.enums.CustomerRank;

/**
 * Khách mua nhiều trong kỳ. Không có mã khách, ngày sinh, địa chỉ; số điện thoại đã che giữa.
 *
 * @param maskedPhone ví dụ {@code 090****567}
 */
public record TopCustomerRow(String name, String maskedPhone, CustomerRank rank, int billCount, double netRevenue,
		LocalDateTime lastPurchaseAt) {
}
