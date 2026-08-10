package com.omegabook.common.dto.sales;

import java.time.LocalDateTime;
import java.util.List;

import com.omegabook.common.dto.catalog.CustomerDto;

/**
 * Đơn lưu tạm.
 *
 * @param voucherCode mã voucher đã nhập khi lưu (dạng hiển thị), {@code null} nếu không có. Đơn tạm không giữ chỗ
 *                    mã: client báo giá lại khi mở đơn, mã không còn dùng được thì báo lí do và bỏ mã
 */
public record DraftDto(String orderId, LocalDateTime createdAt, CustomerDto customer, String employeeId,
		String employeeName, List<DraftLineDto> lines, String voucherCode) {
}
