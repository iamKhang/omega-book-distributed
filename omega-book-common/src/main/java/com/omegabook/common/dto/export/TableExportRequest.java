package com.omegabook.common.dto.export;

import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Bảng danh sách đang hiện trên web, xuất ra Excel cùng mẫu với máy quầy (tiêu đề, ngày in, người in, dòng tên cột).
 * Máy chủ chỉ dựng file từ dữ liệu gửi lên, không đọc thêm gì từ CSDL.
 *
 * @param fileName tên file gợi ý (không có đường dẫn), bỏ trống thì đặt theo tiêu đề
 * @param rows     mỗi dòng có đúng số giá trị bằng số cột: chuỗi, số, {@code true}/{@code false} hoặc {@code null}
 */
public record TableExportRequest(@NotBlank(message = "Vui lòng nhập tiêu đề") @Size(max = 200) String title,
		@Size(max = 120) String fileName,
		@NotEmpty(message = "Bảng phải có ít nhất một cột") @Size(max = 100) List<@Valid ExportColumn> columns,
		@NotNull List<List<Object>> rows) {
}
