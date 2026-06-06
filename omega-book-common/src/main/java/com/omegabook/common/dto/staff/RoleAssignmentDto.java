package com.omegabook.common.dto.staff;

/**
 * Một phân công vai trò.
 *
 * @param storeId {@code null} = toàn chuỗi
 */
public record RoleAssignmentDto(String roleId, String roleName, String storeId, String storeName) {
}
