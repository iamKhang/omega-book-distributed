package com.omegabook.common.dto.report;

import java.util.List;

import com.omegabook.common.enums.ReportGrouping;

/**
 * Báo cáo doanh thu.
 *
 * @param totals        tổng kỳ
 * @param compareTotals tổng kỳ so sánh ({@code null} khi không so sánh)
 * @param series        theo ngày, tuần hoặc tháng, chỉ tới {@link ReportHeader#effectiveTo()}
 * @param compareSeries kỳ so sánh, rỗng khi không so sánh. Luôn cùng số phần tử với {@code series}: phần tử thứ i là
 *                      nhóm thứ i lùi như cách lùi cả kỳ (cùng độ dài, trừ khi tháng ngắn hơn); {@code null} khi nhóm
 *                      đó không có ngày tương ứng (ví dụ ngày 29–31/3 so với tháng 2)
 * @param byStore       theo cửa hàng
 * @param byVatRate     theo thuế suất
 */
public record SalesReportDto(ReportHeader header, ReportGrouping grouping, SalesFigures totals,
		SalesFigures compareTotals, List<SalesPoint> series, List<SalesPoint> compareSeries, List<StoreSales> byStore,
		List<VatRateLine> byVatRate, PaymentSummary payments) {
}
