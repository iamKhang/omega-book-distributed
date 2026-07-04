package com.omegabook.common.dto.promotion;

import java.time.LocalDateTime;

import com.omegabook.common.enums.PromotionAction;

public record PromotionLogDto(LocalDateTime at, String employeeId, String employeeName, PromotionAction action,
		String detail) {
}
