package com.omegabook.common.dto.cash;

import java.time.LocalDate;
import java.time.LocalDateTime;

import com.omegabook.common.enums.CashSessionStatus;

/**
 * Một dòng trong danh sách ca thu ngân.
 *
 * @param businessDate ngày làm việc (ngày mở ca)
 * @param variance     chênh lệch khi kết ca: dương là thừa, âm là thiếu
 * @param needsReview  chênh lệch vượt ngưỡng mà người đồng kiểm không phải quản lý: cần quản lý xác nhận
 * @param explained    đã ghi lí do chênh lệch (luôn {@code true} khi không chênh lệch)
 */
public record CashSessionSummaryDto(String sessionId, String storeId, String storeName, String registerId,
		String registerName, CashSessionStatus status, LocalDate businessDate, LocalDateTime openedAt,
		String openedByName, LocalDateTime closedAt, String closedByName, Double counted, Double variance,
		boolean needsReview, boolean reviewed, boolean explained) {
}
