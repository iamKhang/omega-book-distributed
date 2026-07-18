package com.omegabook.common.dto.cash;

import java.time.LocalDate;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

/**
 * Kết toán ngày.
 *
 * @param atmSettlement tổng tiền theo phiếu chốt của máy POS ngân hàng trong ngày
 */
public record DayCloseRequest(@NotBlank(message = "Vui lòng chọn cửa hàng") String storeId,
		@NotNull(message = "Vui lòng chọn ngày") LocalDate businessDate,
		@PositiveOrZero(message = "Tổng tiền máy POS không được âm") double atmSettlement,
		@Size(max = 500, message = "Ghi chú tối đa 500 kí tự") String note) {
}
