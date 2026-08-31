package com.omegabook.common.dto.release;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** @param reason lí do thu hồi (ghi nhật ký, hiện trong lịch sử) */
public record WithdrawReleaseRequest(@NotBlank(message = "Vui lòng nhập lí do thu hồi") @Size(max = 255,
		message = "Lí do tối đa 255 kí tự") String reason) {
}
