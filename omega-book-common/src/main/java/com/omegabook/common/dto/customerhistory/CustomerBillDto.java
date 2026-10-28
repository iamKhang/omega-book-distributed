package com.omegabook.common.dto.customerhistory;

import java.time.LocalDateTime;

import com.omegabook.common.enums.PaymentMethod;

/**
 * Một hoá đơn trong lịch sử mua hàng của khách.
 *
 * @param storeName   cửa hàng bán, {@code null} với hoá đơn cũ không ghi cửa hàng
 * @param itemCount   tổng số lượng sản phẩm
 * @param lineCount   số dòng (số sản phẩm khác nhau)
 * @param returnCount số đơn đổi trả đang chờ hoặc đã xác nhận của hoá đơn
 * @param voucherCode mã voucher đã dùng (dạng hiển thị), {@code null} nếu không dùng
 */
public record CustomerBillDto(String orderId, LocalDateTime orderAt, String storeId, String storeName,
		String employeeName, int itemCount, int lineCount, double subTotal, double totalDue,
		PaymentMethod paymentMethod, int returnCount, String voucherCode) {
}
