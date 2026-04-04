package com.omegabook.common.dto.returns;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Tài khoản ngân hàng khách để lại để kế toán chuyển khoản hoàn tiền. */
public record BankAccount(
		@NotBlank(message = "Vui lòng nhập tên ngân hàng") @Size(max = 100, message = "Tên ngân hàng tối đa 100 kí tự") String bankName,
		@NotBlank(message = "Vui lòng nhập số tài khoản") @Pattern(regexp = "\\d{6,20}", message = "Số tài khoản chỉ gồm 6-20 chữ số") String accountNumber,
		@NotBlank(message = "Vui lòng nhập tên chủ tài khoản") @Size(max = 100, message = "Tên chủ tài khoản tối đa 100 kí tự") String accountHolder) {
}
