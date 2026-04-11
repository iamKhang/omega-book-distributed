package com.omegabook.server.returns;

import java.time.LocalDate;

import com.omegabook.common.enums.RefundStatus;
import com.omegabook.common.enums.ReturnStatus;
import com.omegabook.common.enums.ReturnType;

/**
 * @param query mã đơn đổi trả, mã hóa đơn (tiền tố), số điện thoại (tiền tố) hoặc tên khách hàng
 */
record ReturnFilter(String query, ReturnType type, ReturnStatus status, RefundStatus refundStatus, LocalDate from,
		LocalDate to) {
}
