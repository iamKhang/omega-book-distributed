package com.omegabook.common.dto.staff;

import java.time.LocalDateTime;

import com.omegabook.common.enums.SessionEndReason;

/**
 * Một phiên đăng nhập.
 *
 * @param storeId       cửa hàng gốc lúc đăng nhập ({@code null} với phiên trước giai đoạn 7)
 * @param clientAddress địa chỉ IP của máy đăng nhập
 * @param endReason     {@code null} khi phiên đang mở
 * @param current       phiên của chính người đang xem
 */
public record LoginSessionDto(String sessionId, String employeeId, String employeeName, String storeId,
		String storeName, LocalDateTime startedAt, LocalDateTime endedAt, String clientAddress,
		SessionEndReason endReason, String endedByName, boolean current) {
}
