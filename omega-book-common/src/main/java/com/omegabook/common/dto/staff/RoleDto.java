package com.omegabook.common.dto.staff;

import java.util.Set;

import com.omegabook.common.enums.Permission;

/**
 * Vai trò = một tập quyền.
 *
 * @param admin           vai trò Quản trị hệ thống: mọi quyền, không sửa, xoá được
 * @param assignmentCount số phân công đang dùng vai trò này
 */
public record RoleDto(String roleId, String name, String description, boolean admin, Set<Permission> permissions,
		long assignmentCount) {
}
