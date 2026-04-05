package com.omegabook.server.orders;

import java.time.LocalDate;

/**
 * Bộ lọc danh sách hóa đơn. Mọi trường đều không bắt buộc.
 *
 * @param orderId    tiền tố mã hóa đơn
 * @param customer   mã khách hàng (tiền tố), số điện thoại (tiền tố) hoặc tên (chứa)
 * @param minTotal   tổng tiền phải trả tối thiểu (tính cả)
 * @param maxTotal   tổng tiền phải trả tối đa (không tính)
 */
public record BillFilter(String orderId, String customer, String employeeId, LocalDate from, LocalDate to,
		Double minTotal, Double maxTotal) {
}
