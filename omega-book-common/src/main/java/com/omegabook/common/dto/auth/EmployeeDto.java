package com.omegabook.common.dto.auth;

import com.omegabook.common.enums.EmployeeRole;

/**
 * @param roleName vai trò dạng chuỗi như trong CSDL (để hiển thị, tương thích màn hình cũ)
 */
public record EmployeeDto(String employeeId, String name, EmployeeRole role, String roleName, String phoneNumber,
		String storeId, String storeName) {
}
