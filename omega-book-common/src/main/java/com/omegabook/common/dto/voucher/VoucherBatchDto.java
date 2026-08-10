package com.omegabook.common.dto.voucher;

import java.time.LocalDate;

import com.omegabook.common.enums.CustomerRank;
import com.omegabook.common.enums.DiscountType;

/**
 * Điều kiện của một đợt phát hành voucher (không kèm cửa hàng, số mã). Ý nghĩa các trường như
 * {@link VoucherBatchRequest}.
 *
 * @param batchId mã đợt: {@code VC} + ddMMyyyy + 4 chữ số
 */
public record VoucherBatchDto(String batchId, String name, String prefix, DiscountType discountType, double discount,
		Double maxDiscount, double minSubtotal, boolean membersOnly, CustomerRank minimumRank,
		boolean combineWithOrderPromotion, boolean excludeDiscountedItems, boolean customerBound, LocalDate startDate,
		LocalDate endDate, Integer validDays) {
}
