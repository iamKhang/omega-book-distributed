package com.omegabook.common.dto.report;

import java.util.List;

/**
 * Báo cáo khách hàng.
 *
 * @param compareTotals {@code null} khi không so sánh
 * @param topCustomers  tối đa 20 khách có doanh thu thuần cao nhất
 */
public record CustomerReportDto(ReportHeader header, CustomerFigures totals, CustomerFigures compareTotals,
		List<RankRow> byRank, List<DemographicRow> byDemographic, List<TopCustomerRow> topCustomers) {
}
