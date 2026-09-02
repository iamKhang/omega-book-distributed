package com.omegabook.common.dto.payment;

import java.time.LocalDateTime;

import com.omegabook.common.enums.GatewayRefundStatus;
import com.omegabook.common.enums.PaymentProvider;

/**
 * Hoàn tiền của một giao dịch cổng.
 *
 * @param returnOrderId đơn đổi trả sinh ra khoản hoàn ({@code null}: hoàn tiền của giao dịch không thành hoá đơn)
 */
public record GatewayRefundDto(long refundId, String attemptId, String returnOrderId, PaymentProvider provider,
		double amount, GatewayRefundStatus status, String providerRefundId, String message, LocalDateTime createdAt,
		LocalDateTime completedAt, String createdByName) {
}
