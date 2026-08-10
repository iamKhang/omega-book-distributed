package com.omegabook.common.dto.catalog;

import java.time.LocalDateTime;
import java.util.List;

import com.omegabook.common.enums.ProductImportStatus;

/**
 * Kết quả kiểm tra (và sau đó là kết quả ghi) của một lần nhập sản phẩm từ Excel.
 *
 * @param importId          mã lần nhập ({@code NSP} + ngày + 4 số)
 * @param fileName          tên file người dùng tải lên (chỉ để hiển thị)
 * @param expiresAt         hạn ghi: quá thời điểm này lần nhập hết hạn, phải tải file lên lại
 * @param totalRows         số dòng có dữ liệu
 * @param validRows         số dòng hợp lệ sẽ được thêm (trước khi ghi)
 * @param skippedRows       số dòng bỏ qua vì sản phẩm đã có (trùng ISBN hoặc mã vạch)
 * @param errorRows         số dòng lỗi lúc kiểm tra
 * @param warningRows       số dòng có cảnh báo
 * @param createdRows       số sản phẩm đã thêm (sau khi ghi)
 * @param failedRows        số dòng lỗi lúc ghi
 * @param sameFileImportId  lần nhập trước đã ghi đúng file này (cùng nội dung), {@code null} nếu chưa
 */
public record ProductImportDto(String importId, String fileName, String employeeId, String employeeName,
		ProductImportStatus status, LocalDateTime uploadedAt, LocalDateTime committedAt, LocalDateTime expiresAt,
		int totalRows, int validRows, int skippedRows, int errorRows, int warningRows, int createdRows,
		int failedRows, String sameFileImportId, List<ProductImportRowDto> rows) {
}
