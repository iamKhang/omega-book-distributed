package com.omegabook.common.dto.voucher;

import java.time.LocalDateTime;

import com.omegabook.common.enums.VoucherAction;

/**
 * Một dòng nhật ký voucher.
 *
 * @param storeId cửa hàng nơi thao tác (dùng mã, khôi phục mã), {@code null} với thao tác quản lí
 * @param orderId hoá đơn liên quan (dùng mã, khôi phục mã)
 * @param detail  nội dung; mã trong nội dung luôn ở dạng đã che
 */
public record VoucherEventDto(long eventId, LocalDateTime at, VoucherAction action, String employeeId,
		String employeeName, String storeId, String orderId, String detail) {
}
