package com.omegabook.common.dto.pettycash;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Huỷ phiếu thu / phiếu chi (khi ca còn mở). */
public record VoidPettyCashRequest(
		@NotBlank(message = "Vui lòng nhập lí do huỷ phiếu") @Size(max = 500, message = "Lí do tối đa 500 kí tự") String reason) {
}
