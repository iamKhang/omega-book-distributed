package com.omegabook.common.dto.auth;

/** Thông tin phiên đăng nhập hiện tại, kèm quyền mới nhất. */
public record SessionDto(String shiftId, EmployeeDto employee, AccessDto access) {
}
