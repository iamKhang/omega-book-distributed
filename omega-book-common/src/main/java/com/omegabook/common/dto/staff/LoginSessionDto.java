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
 * @param clientApp      ứng dụng đăng nhập ({@code fx}, {@code swing}; {@code null}: bản cũ không gửi)
 * @param clientVersion  phiên bản ứng dụng ({@code 2.1.0}, {@code dev}; {@code null}: không gửi)
 * @param clientPlatform nền tảng ({@code win}, {@code mac}...; {@code null}: không gửi)
 */
public record LoginSessionDto(String sessionId, String employeeId, String employeeName, String storeId,
		String storeName, LocalDateTime startedAt, LocalDateTime endedAt, String clientAddress,
		SessionEndReason endReason, String endedByName, boolean current, String clientApp, String clientVersion,
		String clientPlatform) {

	public LoginSessionDto(String sessionId, String employeeId, String employeeName, String storeId, String storeName,
			LocalDateTime startedAt, LocalDateTime endedAt, String clientAddress, SessionEndReason endReason,
			String endedByName, boolean current) {
		this(sessionId, employeeId, employeeName, storeId, storeName, startedAt, endedAt, clientAddress, endReason,
				endedByName, current, null, null, null);
	}
}
