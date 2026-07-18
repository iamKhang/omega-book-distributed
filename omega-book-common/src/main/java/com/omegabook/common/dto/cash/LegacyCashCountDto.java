package com.omegabook.common.dto.cash;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Phiếu kiểm tiền của hệ thống cũ ({@code KTI…}), chỉ xem.
 *
 * @param difference chênh lệch theo cách tính cũ (tổng đếm − 1.765.000đ)
 */
public record LegacyCashCountDto(String sheetId, LocalDateTime startedAt, LocalDateTime endedAt, double total,
		double difference, String counterName, String witnessName, List<CashCountLine> counts) {
}
