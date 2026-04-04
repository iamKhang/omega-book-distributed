package com.omegabook.common.dto.returns;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import com.omegabook.common.dto.catalog.CustomerDto;

/**
 * Hóa đơn kèm thông tin đổi trả.
 *
 * @param returnDeadline     ngày cuối cùng còn được đổi trả (tính cả ngày đó)
 * @param returnable         {@code false} nếu quá hạn hoặc đã đổi trả hết
 * @param notReturnableReason lí do không đổi trả được, {@code null} nếu {@code returnable}
 */
public record ReturnableBillDto(String orderId, LocalDateTime orderAt, CustomerDto customer, double subTotal,
		double totalDue, LocalDate returnDeadline, boolean returnable, String notReturnableReason,
		List<ReturnableLineDto> lines) {
}
