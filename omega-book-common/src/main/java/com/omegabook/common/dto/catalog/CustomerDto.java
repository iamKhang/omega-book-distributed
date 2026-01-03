package com.omegabook.common.dto.catalog;

import com.omegabook.common.enums.CustomerRank;

/**
 * @param defaultCustomer {@code true} nếu là "khách hàng mặc định" (khách vãng lai, không tích điểm,
 *                        không được dùng khuyến mãi hóa đơn)
 */
public record CustomerDto(String customerId, String name, String phoneNumber, int score, CustomerRank rank,
		boolean defaultCustomer) {
}
