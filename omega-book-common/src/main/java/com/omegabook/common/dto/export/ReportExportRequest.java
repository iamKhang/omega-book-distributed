package com.omegabook.common.dto.export;

import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Báo cáo thống kê đang hiện trên web, xuất ra Excel cùng mẫu với máy quầy: mỗi trang tính ghi tiêu đề, bộ lọc, thời
 * điểm và người xuất, rồi các bảng. Máy chủ chỉ dựng file từ dữ liệu gửi lên.
 *
 * @param filterLines các dòng mô tả bộ lọc, ví dụ "Cửa hàng: Toàn chuỗi"
 */
public record ReportExportRequest(@NotBlank(message = "Vui lòng nhập tiêu đề") @Size(max = 200) String title,
		@Size(max = 120) String fileName, @Size(max = 20) List<@Size(max = 500) String> filterLines,
		@NotEmpty(message = "Cần ít nhất một trang tính") @Size(max = 20) List<@Valid Sheet> sheets) {

	/** Một trang tính: tên (tối đa 31 kí tự trong Excel, tự cắt) và các bảng xếp lần lượt. */
	public record Sheet(@NotBlank @Size(max = 100) String name, @NotEmpty @Size(max = 20) List<@Valid Table> tables) {
	}

	/**
	 * Một bảng.
	 *
	 * @param caption        tên bảng in phía trên, {@code null} nếu không cần
	 * @param rows           mỗi dòng có đúng số giá trị bằng số cột; một ô có cách ghi riêng thì gửi
	 *                       {@code {"value": ..., "format": "MONEY"}}
	 * @param lastRowIsTotal dòng cuối là dòng tổng (in đậm)
	 */
	public record Table(@Size(max = 200) String caption,
			@NotEmpty @Size(max = 100) List<@Valid ExportColumn> columns, @NotNull List<List<Object>> rows,
			boolean lastRowIsTotal) {
	}
}
