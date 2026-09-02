package com.omegabook.common.dto.payment;

import java.util.List;

/** Chi tiết giao dịch cổng: nhật ký và các khoản hoàn. */
public record PaymentTransactionDetailDto(PaymentTransactionDto transaction, List<PaymentEventDto> events,
		List<GatewayRefundDto> refunds) {
}
