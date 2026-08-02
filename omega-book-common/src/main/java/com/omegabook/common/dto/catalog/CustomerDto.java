package com.omegabook.common.dto.catalog;

import java.time.LocalDate;

import com.omegabook.common.enums.CustomerRank;
import com.omegabook.common.enums.Gender;

/**
 * @param defaultCustomer {@code true} nếu là "khách hàng mặc định" (khách vãng lai, không tích điểm,
 *                        không được dùng khuyến mãi hóa đơn)
 */
public record CustomerDto(String customerId, String name, String phoneNumber, int score, CustomerRank rank,
		boolean defaultCustomer, Gender gender, LocalDate dateOfBirth, String address) {
}
