package com.omegabook.common.dto.cash;

import java.time.LocalDateTime;

/**
 * Phiếu kết toán của hệ thống cũ ({@code KTO…}), chỉ xem.
 *
 * @param withdraw   "tiền rút" theo cách tính cũ (doanh thu − ATM)
 * @param difference chênh lệch theo cách tính cũ (tiền đếm − tiền rút − 1.765.000đ)
 * @param cashCount  phiếu kiểm tiền đi kèm ({@code null} nếu thiếu)
 */
public record LegacyAccountingDto(String voucherId, LocalDateTime startedAt, LocalDateTime endedAt, double sale,
		double payViaAtm, double withdraw, double difference, int billCount, LegacyCashCountDto cashCount) {
}
