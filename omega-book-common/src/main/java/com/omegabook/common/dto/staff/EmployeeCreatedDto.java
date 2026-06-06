package com.omegabook.common.dto.staff;

/**
 * Nhân viên vừa thêm.
 *
 * @param temporaryPassword mật khẩu tạm, chỉ trả về một lần; nhân viên đổi mật khẩu ở màn hình đăng nhập
 */
public record EmployeeCreatedDto(EmployeeDetailDto employee, String temporaryPassword) {
}
