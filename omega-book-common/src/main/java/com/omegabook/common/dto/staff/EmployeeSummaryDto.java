package com.omegabook.common.dto.staff;

import java.util.List;

/**
 * Một dòng trong danh sách nhân viên.
 *
 * @param roles các phân công dạng "Vai trò (cửa hàng)" để xem nhanh
 */
public record EmployeeSummaryDto(String employeeId, String name, String title, String phoneNumber, String storeId,
		String storeName, boolean active, List<String> roles) {
}
