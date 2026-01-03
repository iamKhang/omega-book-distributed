package com.omegabook.common.dto.auth;

import jakarta.validation.constraints.NotBlank;

/**
 * Đổi mật khẩu từ màn hình đăng nhập (chưa cần phiên đăng nhập): xác thực bằng
 * mã nhân viên và mật khẩu hiện tại.
 */
public record ChangePasswordRequest(@NotBlank(message = "Vui lòng nhập mã nhân viên") String employeeId, @NotBlank(message = "Vui lòng nhập mật khẩu hiện tại") String currentPassword,
		@NotBlank(message = "Vui lòng nhập mật khẩu mới") String newPassword) {
}
