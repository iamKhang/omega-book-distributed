package com.omegabook.common.dto.cash;

import jakarta.validation.constraints.PositiveOrZero;

/** Số tờ (đồng) của một mệnh giá khi đếm két. */
public record CashCountLine(int denomination,
		@PositiveOrZero(message = "Số tờ không được âm") int quantity) {

	public double amount() {
		return (double) denomination * quantity;
	}
}
