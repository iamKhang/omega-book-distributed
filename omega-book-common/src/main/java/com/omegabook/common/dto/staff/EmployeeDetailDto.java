package com.omegabook.common.dto.staff;

import java.time.LocalDate;

/**
 * Hồ sơ nhân viên.
 *
 * @param title chức danh, chỉ để hiển thị (quyền nằm ở phân công)
 * @param male  {@code true} = nam
 */
public record EmployeeDetailDto(String employeeId, String name, String title, boolean male, LocalDate dateOfBirth,
		String phoneNumber, String citizenId, String address, String storeId, String storeName, boolean active) {
}
