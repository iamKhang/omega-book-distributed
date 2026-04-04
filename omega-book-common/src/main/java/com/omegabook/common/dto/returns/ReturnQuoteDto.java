package com.omegabook.common.dto.returns;

import java.util.List;

/**
 * Kết quả tính tiền của một đơn đổi trả (server tính, client chỉ hiển thị).
 *
 * @param returnValue   tổng giá trị hàng khách trả
 * @param exchangeValue tổng giá trị hàng khách nhận thay thế
 * @param refund        số tiền cửa hàng phải hoàn (chuyển khoản), {@code = max(returnValue - exchangeValue, 0)}
 * @param amountDue     số tiền khách phải trả thêm tại quầy, {@code = max(exchangeValue - returnValue, 0)}
 */
public record ReturnQuoteDto(List<ReturnLineDto> lines, List<ExchangeLineDto> exchangeItems, double returnValue,
		double exchangeValue, double refund, double amountDue) {
}
