package com.omegabook.common.dto.auth;

import jakarta.validation.constraints.NotBlank;

/**
 * @param employeeId mã nhân viên (cũng là tên đăng nhập)
 * @param password   mật khẩu
 * @param force      {@code true} để đóng phiên đang mở ở thiết bị khác rồi đăng nhập
 */
public record LoginRequest(@NotBlank(message = "Vui lòng nhập mã nhân viên") String employeeId, @NotBlank(message = "Vui lòng nhập mật khẩu") String password, Boolean force) {

	public LoginRequest(String employeeId, String password) {
		this(employeeId, password, false);
	}

	public boolean forceLogin() {
		return Boolean.TRUE.equals(force);
	}
}
