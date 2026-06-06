package com.omegabook.common.dto.staff;

import com.omegabook.common.enums.Permission;

/**
 * Một quyền lẻ của nhân viên.
 *
 * @param storeId {@code null} = toàn chuỗi
 * @param grant   {@code true} = cộng thêm, {@code false} = trừ đi (trừ thắng cộng)
 */
public record PermissionOverrideDto(Permission permission, String storeId, String storeName, boolean grant) {
}
