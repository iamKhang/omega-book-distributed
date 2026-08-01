package com.omegabook.common.dto.report;

import java.time.LocalDate;

/** Số liệu của một ngày, tuần hoặc tháng trong kỳ ({@code from}, {@code to} đã cắt theo kỳ). */
public record SalesPoint(LocalDate from, LocalDate to, SalesFigures figures) {
}
