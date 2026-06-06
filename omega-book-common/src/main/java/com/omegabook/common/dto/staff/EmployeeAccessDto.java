package com.omegabook.common.dto.staff;

import java.util.List;

import com.omegabook.common.dto.auth.AccessDto;

/**
 * Phân công, quyền lẻ và quyền thực tế của một nhân viên.
 *
 * @param effective quyền sau khi gộp tất cả
 */
public record EmployeeAccessDto(String employeeId, String employeeName, String homeStoreId,
		List<RoleAssignmentDto> assignments, List<PermissionOverrideDto> overrides, AccessDto effective) {
}
