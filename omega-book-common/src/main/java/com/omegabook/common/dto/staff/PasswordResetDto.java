package com.omegabook.common.dto.staff;

/** Mật khẩu tạm sau khi đặt lại, chỉ trả về một lần. */
public record PasswordResetDto(String temporaryPassword) {
}
