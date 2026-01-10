package com.omegabook.common.dto.catalog;

import java.time.LocalDate;

import com.omegabook.common.enums.CustomerRank;
import com.omegabook.common.enums.DiscountType;

/**
 * @param discount     phần trăm (khi {@code discountType = PERCENT}) hoặc số tiền (khi {@code PRICE})
 * @param minimumRank  hạng thành viên tối thiểu (chỉ có với khuyến mãi hóa đơn)
 */
public record PromotionDto(String promotionId, DiscountType discountType, double discount, LocalDate startedDate,
		LocalDate endedDate, CustomerRank minimumRank) {
}
