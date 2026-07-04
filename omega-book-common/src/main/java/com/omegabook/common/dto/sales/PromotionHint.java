package com.omegabook.common.dto.sales;

import com.omegabook.common.dto.catalog.PromotionDto;

/**
 * Khuyến mãi hoá đơn khách gần đạt: đủ mọi điều kiện trừ giá trị đơn tối thiểu.
 *
 * @param missingAmount   số tiền cần mua thêm
 * @param discountAmount  số tiền giảm nếu đạt đúng mức tối thiểu
 */
public record PromotionHint(PromotionDto promotion, double missingAmount, double discountAmount) {
}
