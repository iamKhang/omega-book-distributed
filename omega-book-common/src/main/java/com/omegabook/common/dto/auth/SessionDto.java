package com.omegabook.common.dto.auth;

/** Thông tin phiên đăng nhập hiện tại. */
public record SessionDto(String shiftId, EmployeeDto employee) {
}
