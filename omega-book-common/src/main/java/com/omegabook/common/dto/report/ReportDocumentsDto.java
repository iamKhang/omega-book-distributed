package com.omegabook.common.dto.report;

import java.util.List;

/**
 * Chứng từ của một khoảng ngày, mới nhất trước.
 *
 * @param truncated có nhiều hơn số dòng trả về (chọn khoảng ngắn hơn để xem hết)
 */
public record ReportDocumentsDto(ReportHeader header, List<ReportDocumentDto> documents, boolean truncated) {
}
