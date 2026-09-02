package com.omegabook.common.dto.payment;

import com.omegabook.common.dto.cash.Confirmation;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Xác nhận tay "đã nhận tiền" khi cổng báo chậm (khách đưa màn hình chuyển khoản thành công). Cần quyền
 * {@code PAYMENT_MANUAL_CONFIRM}: người đang đăng nhập có quyền, hoặc một người có quyền xác nhận tại chỗ bằng mật khẩu
 * ({@code approver}).
 *
 * @param note      bắt buộc: căn cứ (ví dụ "Khách đưa màn hình CK thành công lúc 10:42, MBBank")
 * @param reference mã giao dịch trên màn hình của khách, nếu có
 */
public record ManualConfirmRequest(
		@NotBlank(message = "Vui lòng ghi căn cứ xác nhận") @Size(max = 500, message = "Ghi chú tối đa 500 kí tự") String note,
		@Size(max = 100, message = "Mã giao dịch tối đa 100 kí tự") String reference, @Valid Confirmation approver) {
}
