package com.omegabook.common.dto.returns;

import java.time.LocalDateTime;

import com.omegabook.common.enums.GatewayRefundStatus;
import com.omegabook.common.enums.PaymentMethod;
import com.omegabook.common.enums.RefundStatus;

/**
 * Một khoản hoàn tiền (màn hình kế toán).
 *
 * @param approvedAt        thời điểm đơn đổi trả được xác nhận
 * @param dueAt             hạn chót phải chuyển khoản
 * @param overdue           đang chờ hoàn và đã quá hạn
 * @param paymentMethod     hình thức khách đã trả hoá đơn gốc
 * @param gatewayStatus     hoá đơn trả qua ví MoMo: trạng thái hoàn qua MoMo ({@code null}: hoàn bằng chuyển khoản như
 *                          thường)
 * @param gatewayMessage    lời nhắn của cổng khi hoàn lỗi
 */
public record RefundDto(String returnOrderId, String orderId, String customerName, String customerPhone,
		double amount, BankAccount bankAccount, LocalDateTime approvedAt, LocalDateTime dueAt, boolean overdue,
		RefundStatus status, LocalDateTime refundedAt, String refundedByName, String reference,
		PaymentMethod paymentMethod, GatewayRefundStatus gatewayStatus, String gatewayMessage) {

	public RefundDto(String returnOrderId, String orderId, String customerName, String customerPhone, double amount,
			BankAccount bankAccount, LocalDateTime approvedAt, LocalDateTime dueAt, boolean overdue,
			RefundStatus status, LocalDateTime refundedAt, String refundedByName, String reference) {
		this(returnOrderId, orderId, customerName, customerPhone, amount, bankAccount, approvedAt, dueAt, overdue,
				status, refundedAt, refundedByName, reference, null, null, null);
	}
}
