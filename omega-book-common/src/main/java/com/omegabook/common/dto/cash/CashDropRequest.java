package com.omegabook.common.dto.cash;

import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Nộp tiền giữa ca: rút bớt tiền khỏi két, quản lý xác nhận bằng mật khẩu. */
public record CashDropRequest(@NotEmpty(message = "Vui lòng nhập số tiền nộp") List<@Valid CashCountLine> counts,
		@Size(max = 500, message = "Ghi chú tối đa 500 kí tự") String note,
		@NotNull(message = "Cần quản lý xác nhận") @Valid Confirmation approver) {

	public CashDropRequest {
		counts = counts == null ? null : List.copyOf(counts);
	}
}
