package com.omegabook.common.dto.auth;

import java.time.Instant;

/**
 * @param accessToken JWT gửi kèm mọi request sau đó qua header {@code Authorization: Bearer ...} (JavaFX, Swing);
 *                    {@code null} với bản web: token chỉ nằm trong cookie HttpOnly {@code OMEGA_SESSION}
 * @param expiresAt   thời điểm token hết hạn
 * @param shiftId     mã ca làm việc vừa được mở
 * @param employee    thông tin nhân viên đăng nhập
 * @param access      quyền của nhân viên (để client ẩn hiện chức năng; server luôn kiểm tra lại)
 */
public record LoginResponse(String accessToken, Instant expiresAt, String shiftId, EmployeeDto employee,
		AccessDto access) {
}
