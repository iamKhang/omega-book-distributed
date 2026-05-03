package com.omegabook.common.dto.payables;

import java.time.LocalDate;

/**
 * Công nợ phải trả một nhà cung cấp.
 *
 * @param balance       số còn nợ (âm: nhà cung cấp đang nợ lại cửa hàng)
 * @param overdueAmount phần nợ đã quá hạn (khoản nhập cũ nhất được trừ trước)
 * @param nextDueDate   hạn gần nhất của phần nợ chưa quá hạn
 */
public record SupplierBalanceDto(String supplierId, String supplierName, int paymentTermDays, double balance,
		double overdueAmount, LocalDate nextDueDate) {
}
