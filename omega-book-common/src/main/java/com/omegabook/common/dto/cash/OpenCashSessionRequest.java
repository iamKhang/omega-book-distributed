package com.omegabook.common.dto.cash;

import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Mở ca tại một quầy: đếm tiền đầu ca theo mệnh giá.
 *
 * @param note ghi chú khi tiền đầu ca khác số ca trước để lại
 */
public record OpenCashSessionRequest(@NotBlank(message = "Vui lòng chọn quầy") String registerId,
		@NotNull(message = "Vui lòng nhập số tiền đầu ca") List<@Valid CashCountLine> counts,
		@Size(max = 500, message = "Ghi chú tối đa 500 kí tự") String note) {

	public OpenCashSessionRequest {
		counts = counts == null ? null : List.copyOf(counts);
	}
}
