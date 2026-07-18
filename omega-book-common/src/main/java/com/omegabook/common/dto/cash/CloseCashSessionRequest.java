package com.omegabook.common.dto.cash;

import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

/**
 * Kết ca: đếm mù toàn bộ tiền trong két theo mệnh giá, có người đồng kiểm.
 *
 * @param keptFloat tiền để lại trong két cho ca sau (phần còn lại là tiền nộp)
 */
public record CloseCashSessionRequest(@NotNull(message = "Vui lòng nhập số tiền đếm được") List<@Valid CashCountLine> counts,
		@PositiveOrZero(message = "Tiền để lại không được âm") double keptFloat,
		@Size(max = 500, message = "Ghi chú tối đa 500 kí tự") String note,
		@NotNull(message = "Cần người đồng kiểm") @Valid Confirmation witness) {

	public CloseCashSessionRequest {
		counts = counts == null ? null : List.copyOf(counts);
	}
}
