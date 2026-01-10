package com.omegabook.common.dto.sales;

import com.omegabook.common.dto.catalog.PromotionDto;

/** Một khuyến mãi hóa đơn kèm số tiền nó giảm được cho giỏ hàng hiện tại. */
public record PromotionOption(PromotionDto promotion, double discountAmount) {
}
