package com.omegabook.common.dto.report;

import com.omegabook.common.enums.PromotionKind;

/**
 * Hiệu quả một chương trình khuyến mãi trong kỳ (theo ngày thanh toán; không trừ hàng trả).
 *
 * @param billCount      số hoá đơn được áp dụng
 * @param quantity       số lượng hàng được giảm (khuyến mãi sản phẩm; 0 với khuyến mãi hoá đơn)
 * @param discountAmount tổng tiền giảm
 * @param salesAmount    doanh số (gồm VAT) của các dòng được giảm, hoặc của các hoá đơn được giảm
 */
public record PromotionReportRow(String promotionId, String name, PromotionKind kind, int billCount, int quantity,
		double discountAmount, double salesAmount) {

	/** Giá trị trung bình một hoá đơn được giảm (khuyến mãi hoá đơn), hoặc doanh số dòng / hoá đơn. */
	public double averagePerBill() {
		return billCount == 0 ? 0 : salesAmount / billCount;
	}
}
