package com.omegabook.common.dto.sales;

import java.time.LocalDateTime;

import com.omegabook.common.enums.PaymentMethod;

/**
 * Một dòng trong danh sách hóa đơn.
 *
 * @param returnCount     số đơn đổi trả đang chờ hoặc đã xác nhận của hóa đơn
 * @param voucherCode     mã voucher đã dùng (dạng hiển thị), {@code null} nếu không dùng
 * @param voucherDiscount tiền giảm của voucher
 */
public record BillSummaryDto(String orderId, LocalDateTime orderAt, String employeeId, String employeeName,
		String customerId, String customerName, String customerPhone, double subTotal, double totalDue,
		PaymentMethod paymentMethod, int returnCount, String voucherCode, double voucherDiscount) {
}
