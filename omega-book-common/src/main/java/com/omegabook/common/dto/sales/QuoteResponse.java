package com.omegabook.common.dto.sales;

import java.util.List;

import com.omegabook.common.dto.catalog.CustomerDto;

/**
 * Kết quả tính tiền.
 *
 * @param subTotal             tổng tiền các dòng (sau giảm giá sản phẩm)
 * @param appliedPromotion     khuyến mãi hóa đơn đang áp dụng, có thể {@code null}
 * @param orderDiscount        số tiền giảm của khuyến mãi hóa đơn
 * @param totalDue             số tiền khách phải trả
 * @param availablePromotions  các khuyến mãi hóa đơn khách hàng được dùng (để chọn tay)
 * @param promotionHints       khuyến mãi hóa đơn khách gần đạt (còn thiếu giá trị đơn tối thiểu)
 */
public record QuoteResponse(CustomerDto customer, List<QuoteLine> lines, double subTotal,
		PromotionOption appliedPromotion, double orderDiscount, double totalDue,
		List<PromotionOption> availablePromotions, List<PromotionHint> promotionHints) {
}
