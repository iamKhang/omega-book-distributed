package com.omegabook.common.dto.report;

import java.util.List;

/** Báo cáo hàng hoá: các sản phẩm có bán hoặc bị trả trong kỳ, sắp theo số lượng thực bán giảm dần. */
public record ProductReportDto(ReportHeader header, List<ProductSalesRow> rows) {
}
