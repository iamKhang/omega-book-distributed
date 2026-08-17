package com.omegabook.client.api;

import java.time.LocalDate;

/**
 * Bộ lọc tìm hóa đơn đã thanh toán; trường {@code null} hoặc rỗng là không lọc.
 *
 * @param customer mã khách hàng, số điện thoại (bắt đầu bằng) hoặc tên khách hàng (chứa)
 * @param minTotal số tiền khách trả từ (bao gồm)
 * @param maxTotal số tiền khách trả dưới (không bao gồm)
 */
public record BillQuery(String orderId, String customer, String employeeId, LocalDate from, LocalDate to,
		Double minTotal, Double maxTotal) {

	public static final BillQuery ALL = new BillQuery(null, null, null, null, null, null, null);

	String appendTo(String path, int page, int size) {
		return new QueryString().add("orderId", orderId).add("customer", customer).add("employeeId", employeeId)
				.add("from", from).add("to", to).add("minTotal", minTotal).add("maxTotal", maxTotal)
				.add("page", page).add("size", size).appendTo(path);
	}
}
