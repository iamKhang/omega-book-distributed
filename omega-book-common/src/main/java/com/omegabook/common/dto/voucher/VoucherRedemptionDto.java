package com.omegabook.common.dto.voucher;

import java.time.LocalDateTime;

/**
 * Một lần dùng mã trên hoá đơn.
 *
 * @param discount      số tiền voucher đã giảm cho hoá đơn
 * @param reversedAt    thời điểm mã được khôi phục khi khách trả toàn bộ hoá đơn, {@code null} nếu lần dùng còn hiệu
 *                      lực
 * @param returnOrderId đơn đổi trả làm khôi phục mã
 */
public record VoucherRedemptionDto(String orderId, LocalDateTime usedAt, String storeId, String storeName,
		String employeeId, String employeeName, double discount, LocalDateTime reversedAt, String returnOrderId) {
}
