package com.omegabook.common.dto.voucher;

import java.util.List;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

/**
 * Nhập mã của đối tác (client đọc từ file Excel mẫu). Kiểm tra hết rồi mới ghi: có một mã sai thì không ghi mã nào,
 * lỗi trả về {@code VALIDATION_FAILED} với {@code errors} theo vị trí, ví dụ {@code "codes[3]": "Trùng với dòng 1"}
 * (vị trí tính từ 0).
 */
public record ImportCodesRequest(
		@NotEmpty(message = "Danh sách mã trống") @Size(max = 10_000, message = "Mỗi lần nhập tối đa 10.000 mã") List<String> codes) {
}
