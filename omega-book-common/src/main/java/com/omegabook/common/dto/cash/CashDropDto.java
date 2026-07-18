package com.omegabook.common.dto.cash;

import java.time.LocalDateTime;
import java.util.List;

/** Một lần nộp tiền giữa ca. */
public record CashDropDto(String dropId, LocalDateTime createdAt, String createdById, String createdByName,
		String approvedById, String approvedByName, double amount, String note, List<CashCountLine> counts) {
}
