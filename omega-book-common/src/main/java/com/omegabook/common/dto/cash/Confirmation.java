package com.omegabook.common.dto.cash;

import jakarta.validation.constraints.NotBlank;

/**
 * Người thứ hai xác nhận ngay tại quầy (đồng kiểm khi kết ca, quản lý duyệt nộp tiền) bằng mật khẩu của chính họ.
 */
public record Confirmation(@NotBlank(message = "Vui lòng nhập mã nhân viên người xác nhận") String employeeId,
		@NotBlank(message = "Vui lòng nhập mật khẩu người xác nhận") String password) {

	@Override
	public String toString() {
		return "Confirmation[employeeId=" + employeeId + "]";
	}
}
