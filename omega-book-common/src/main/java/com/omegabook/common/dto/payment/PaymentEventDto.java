package com.omegabook.common.dto.payment;

import java.time.LocalDateTime;

/**
 * Một dòng nhật ký gọi cổng / cổng gọi về. Nội dung đã bỏ chữ kí và mọi khoá bí mật.
 *
 * @param kind    {@code CREATE}, {@code QUERY}, {@code CANCEL}, {@code WEBHOOK}, {@code REFUND}, {@code MANUAL_CONFIRM},
 *                {@code RESOLVE}...
 * @param outcome kết quả ngắn: {@code OK}, {@code ERROR}, {@code INVALID_SIGNATURE}, {@code DUPLICATE}...
 */
public record PaymentEventDto(long eventId, LocalDateTime at, String kind, String outcome, Integer httpStatus,
		String resultCode, String message, String employeeName, String payload) {
}
