package com.omegabook.common.dto.report;

import java.util.List;

/**
 * Báo cáo nhân viên, sắp theo tên.
 *
 * @param cashiers {@code null} khi người xem không có quyền xem quỹ tiền mặt ở mọi cửa hàng trong phạm vi
 */
public record EmployeeReportDto(ReportHeader header, List<SellerRow> sellers, List<CashierRow> cashiers) {
}
