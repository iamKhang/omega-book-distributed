package com.omegabook.common.dto.payables;

import com.omegabook.common.enums.SupplierPaymentMethod;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/** Kế toán ghi nhận đã thanh toán cho nhà cung cấp. */
public record SupplierPaymentRequest(
		@NotNull(message = "Chưa nhập số tiền") @Positive(message = "Số tiền phải lớn hơn 0") Double amount,
		@NotNull(message = "Chưa chọn hình thức thanh toán") SupplierPaymentMethod method,
		@Size(max = 100, message = "Mã giao dịch tối đa 100 kí tự") String reference,
		@Size(max = 500, message = "Ghi chú tối đa 500 kí tự") String note) {
}
