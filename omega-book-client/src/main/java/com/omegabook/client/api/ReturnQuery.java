package com.omegabook.client.api;

import java.time.LocalDate;

import com.omegabook.common.enums.RefundStatus;
import com.omegabook.common.enums.ReturnStatus;
import com.omegabook.common.enums.ReturnType;

/**
 * Bộ lọc tìm đơn đổi trả; trường {@code null} hoặc rỗng là không lọc.
 *
 * @param search mã đơn đổi trả, mã hóa đơn, số điện thoại (bắt đầu bằng) hoặc tên khách hàng (chứa)
 */
public record ReturnQuery(String search, ReturnType type, ReturnStatus status, RefundStatus refundStatus,
		LocalDate from, LocalDate to) {

	public static final ReturnQuery ALL = new ReturnQuery(null, null, null, null, null, null);

	String appendTo(String path, int page, int size) {
		return new QueryString().add("q", search).add("type", type).add("status", status)
				.add("refundStatus", refundStatus).add("from", from).add("to", to).add("page", page)
				.add("size", size).appendTo(path);
	}
}
