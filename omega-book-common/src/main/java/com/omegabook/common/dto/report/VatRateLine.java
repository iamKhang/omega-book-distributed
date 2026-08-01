package com.omegabook.common.dto.report;

/**
 * Doanh số thuần theo một thuế suất.
 *
 * @param rate           thuế suất (%), 0 là không chịu thuế; {@code null} là không rõ thuế suất (hoá đơn, đơn trả
 *                       cũ thiếu dòng hoặc thiếu thuế suất): cả số tiền tính vào doanh thu, không tách được VAT
 * @param netSalesAmount doanh số thuần gồm VAT
 * @param vat            tiền thuế
 * @param netRevenue     doanh thu thuần chưa VAT
 */
public record VatRateLine(Double rate, double netSalesAmount, double vat, double netRevenue) {
}
