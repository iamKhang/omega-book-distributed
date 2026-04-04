package com.omegabook.common.dto.returns;

import java.time.LocalDateTime;

import com.omegabook.common.enums.RefundStatus;
import com.omegabook.common.enums.ReturnStatus;
import com.omegabook.common.enums.ReturnType;

/** Một dòng trong danh sách đơn đổi trả. */
public record ReturnOrderSummaryDto(String returnOrderId, String orderId, LocalDateTime createdAt, ReturnType type,
		ReturnStatus status, String customerName, String employeeName, double refund, double amountDue,
		RefundStatus refundStatus) {
}
