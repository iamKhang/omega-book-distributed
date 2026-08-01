package com.omegabook.common.dto.report;

import java.util.List;

/**
 * Báo cáo khuyến mãi. Dòng hoá đơn trước giai đoạn 6 không ghi chương trình nên không có ở đây.
 *
 * @param billsWithPromotion    số hoá đơn có ít nhất một khuyến mãi (sản phẩm hoặc hoá đơn)
 * @param salesWithPromotion    doanh số (gồm VAT) của các hoá đơn đó
 * @param billsWithoutPromotion số hoá đơn không có khuyến mãi
 * @param salesWithoutPromotion doanh số của các hoá đơn đó
 */
public record PromotionReportDto(ReportHeader header, List<PromotionReportRow> rows, int billsWithPromotion,
		double salesWithPromotion, int billsWithoutPromotion, double salesWithoutPromotion) {
}
