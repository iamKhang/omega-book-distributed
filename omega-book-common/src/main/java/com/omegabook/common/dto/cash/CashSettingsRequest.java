package com.omegabook.common.dto.cash;

import jakarta.validation.constraints.PositiveOrZero;

public record CashSettingsRequest(@PositiveOrZero(message = "Tiền lẻ đầu ca không được âm") double openingFloat,
		@PositiveOrZero(message = "Ngưỡng chênh lệch không được âm") double varianceTolerance) {
}
