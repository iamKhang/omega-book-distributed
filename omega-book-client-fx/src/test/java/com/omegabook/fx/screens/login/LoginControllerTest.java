package com.omegabook.fx.screens.login;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;

/** Kiểm tra biểu mẫu đổi mật khẩu giống bản Swing. */
class LoginControllerTest {

	@Test
	void changePasswordValidationMatchesSwingMessages() {
		assertEquals("Mã đăng nhập không được bỏ trống!", LoginController.validateChange("", "a", "b", "b"));
		assertEquals("Mật khẩu không được bỏ trống!", LoginController.validateChange("NV1", "", "b", "b"));
		assertEquals("Mật khẩu mới không được bỏ trống!", LoginController.validateChange("NV1", "a", "", ""));
		assertEquals("Bạn chưa xác nhận mật khẩu mới", LoginController.validateChange("NV1", "a", "b", ""));
		assertEquals("Mật khẩu xác nhận không trùng khớp!", LoginController.validateChange("NV1", "a", "b", "c"));
		assertNull(LoginController.validateChange("NV1", "a", "b", "b"));
	}
}
