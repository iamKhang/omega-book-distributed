package com.omegabook.common.dto.sales;

import java.time.LocalDateTime;
import java.util.List;

import com.omegabook.common.dto.catalog.CustomerDto;

public record DraftDto(String orderId, LocalDateTime createdAt, CustomerDto customer, String employeeId,
		String employeeName, List<DraftLineDto> lines) {
}
