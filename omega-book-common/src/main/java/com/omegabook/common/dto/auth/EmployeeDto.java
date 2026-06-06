package com.omegabook.common.dto.auth;

/**
 * Nhân viên đang đăng nhập.
 *
 * @param title chức danh (chỉ để hiển thị; quyền nằm ở {@link AccessDto})
 */
public record EmployeeDto(String employeeId, String name, String title, String phoneNumber, String storeId,
		String storeName) {
}
