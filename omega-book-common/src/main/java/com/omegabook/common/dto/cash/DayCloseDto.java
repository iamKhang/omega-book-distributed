package com.omegabook.common.dto.cash;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Phiếu kết toán ngày của một cửa hàng.
 *
 * @param atmDifference tổng máy POS ngân hàng trừ tiền ATM theo hệ thống
 */
public record DayCloseDto(String dayCloseId, String storeId, String storeName, LocalDate businessDate,
		LocalDateTime createdAt, String createdById, String createdByName, CashTotalsDto totals, double varianceTotal,
		double cashToDeposit, double atmSettlement, double atmDifference, String note,
		List<CashSessionSummaryDto> sessions) {
}
