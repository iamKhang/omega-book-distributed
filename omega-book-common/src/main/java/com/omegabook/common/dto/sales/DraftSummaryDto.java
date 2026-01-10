package com.omegabook.common.dto.sales;

import java.time.LocalDateTime;

public record DraftSummaryDto(String orderId, LocalDateTime createdAt, String customerId, String customerName,
		String employeeId, String employeeName, int itemCount) {
}
