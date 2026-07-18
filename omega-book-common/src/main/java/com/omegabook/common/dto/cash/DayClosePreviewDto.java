package com.omegabook.common.dto.cash;

import java.time.LocalDate;
import java.util.List;

/**
 * Số liệu kết toán một ngày của cửa hàng trước khi chốt.
 *
 * @param cashToDeposit tiền mặt phải nộp: nộp giữa ca + nộp khi kết ca
 * @param blockers      lí do chưa chốt được (ca chưa kết, chênh lệch chưa giải trình, chưa duyệt); rỗng là chốt được
 * @param dayCloseId    phiếu kết toán nếu ngày đã chốt
 */
public record DayClosePreviewDto(String storeId, String storeName, LocalDate businessDate, CashTotalsDto totals,
		double varianceTotal, double cashToDeposit, List<CashSessionSummaryDto> sessions, List<String> blockers,
		String dayCloseId) {
}
