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
 * @param voucher              voucher đang áp dụng, {@code null} nếu không nhập mã. {@code totalDue = subTotal −
 *                             orderDiscount − voucher.discountAmount}
 * @param betterPromotion      voucher không dùng chung được với khuyến mãi hoá đơn mà khuyến mãi hoá đơn tốt nhất lại
 *                             giảm nhiều hơn voucher: gợi ý bỏ mã; {@code null} nếu không có
 */
public record QuoteResponse(CustomerDto customer, List<QuoteLine> lines, double subTotal,
		PromotionOption appliedPromotion, double orderDiscount, double totalDue,
		List<PromotionOption> availablePromotions, List<PromotionHint> promotionHints, VoucherApplied voucher,
		PromotionOption betterPromotion) {

	/** Số tiền voucher giảm (0 nếu không có voucher). */
	public double voucherDiscount() {
		return voucher == null ? 0 : voucher.discountAmount();
	}
}
