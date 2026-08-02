package com.omegabook.client.report;

import java.time.LocalDate;

import com.omegabook.common.enums.ReportCompare;

/**
 * Bộ lọc đang chọn trên màn hình thống kê.
 *
 * @param storeId cửa hàng, {@code null} = mọi cửa hàng người đăng nhập được xem thống kê
 * @param compare kỳ so sánh ({@link ReportCompare#NONE} với màn hình không so sánh)
 */
public record ReportFilter(String storeId, LocalDate from, LocalDate to, ReportCompare compare) {
}
