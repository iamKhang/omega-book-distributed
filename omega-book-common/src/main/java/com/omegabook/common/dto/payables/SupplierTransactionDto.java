package com.omegabook.common.dto.payables;

import com.omegabook.common.enums.SupplierPaymentMethod;
import com.omegabook.common.enums.SupplierTransactionType;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * Một dòng sổ chi tiết công nợ nhà cung cấp.
 *
 * @param amount       dương: tăng nợ (nhập hàng); âm: giảm nợ (trả hàng, thanh toán)
 * @param balanceAfter công nợ sau phát sinh
 * @param dueDate      hạn thanh toán (chỉ với nhập hàng)
 */
public record SupplierTransactionDto(long id, LocalDateTime createdAt, SupplierTransactionType type,
		String referenceId, double amount, double balanceAfter, LocalDate dueDate, SupplierPaymentMethod method,
		String paymentReference, String employeeName, String note) {
}
