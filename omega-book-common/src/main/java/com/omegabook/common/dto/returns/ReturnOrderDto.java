package com.omegabook.common.dto.returns;

import java.time.LocalDateTime;
import java.util.List;

import com.omegabook.common.dto.catalog.CustomerDto;
import com.omegabook.common.enums.PaymentMethod;
import com.omegabook.common.enums.RefundStatus;
import com.omegabook.common.enums.ReturnStatus;
import com.omegabook.common.enums.ReturnType;

/**
 * Chi tiết một đơn đổi trả.
 *
 * @param amountDuePaymentMethod cách khách trả phần chênh lệch (khi duyệt đơn có {@code amountDue > 0})
 * @param pointsChange           điểm tích lũy đã cộng (+) hoặc trừ (-) cho khách khi duyệt
 * @param legacy                 đơn lập từ hệ thống cũ: chỉ có số tiền hoàn, không có chi tiết giá trị
 */
public record ReturnOrderDto(String returnOrderId, String orderId, LocalDateTime createdAt, String employeeId,
		String employeeName, CustomerDto customer, ReturnType type, ReturnStatus status, String reason,
		List<ReturnLineDto> lines, List<ExchangeLineDto> exchangeItems, double returnValue, double exchangeValue,
		double refund, double amountDue, PaymentMethod amountDuePaymentMethod, BankAccount bankAccount,
		RefundStatus refundStatus, LocalDateTime refundDueAt, String decidedById, String decidedByName,
		LocalDateTime decidedAt, String refundedById, String refundedByName, LocalDateTime refundedAt,
		String refundReference, int pointsChange, boolean legacy) {
}
