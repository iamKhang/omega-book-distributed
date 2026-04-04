package com.omegabook.common.dto.returns;

import java.time.LocalDateTime;

import com.omegabook.common.enums.RefundStatus;

/**
 * Một khoản hoàn tiền chuyển khoản (màn hình kế toán).
 *
 * @param approvedAt thời điểm đơn đổi trả được xác nhận
 * @param dueAt      hạn chót phải chuyển khoản
 * @param overdue    đang chờ hoàn và đã quá hạn
 */
public record RefundDto(String returnOrderId, String orderId, String customerName, String customerPhone,
		double amount, BankAccount bankAccount, LocalDateTime approvedAt, LocalDateTime dueAt, boolean overdue,
		RefundStatus status, LocalDateTime refundedAt, String refundedByName, String reference) {
}
