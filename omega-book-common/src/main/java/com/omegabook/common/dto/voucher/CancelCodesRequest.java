package com.omegabook.common.dto.voucher;

import java.util.List;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Huỷ mã chưa phát hành hoặc đã phát hành (mã đã dùng, đã huỷ bị bỏ qua). Chọn các mã ({@code codeIds}) hoặc một
 * khoảng mã theo thứ tự tạo ({@code fromCode}, {@code toCode}, ví dụ khi mất một xấp phiếu). Không khôi phục được.
 */
public record CancelCodesRequest(List<Long> codeIds, String fromCode, String toCode,
		@NotBlank(message = "Vui lòng nhập lí do huỷ") @Size(max = 500, message = "Lí do tối đa 500 kí tự") String reason) {

	public CancelCodesRequest {
		codeIds = codeIds == null ? List.of() : List.copyOf(codeIds);
	}
}
