package com.omegabook.common.dto.staff;

import com.omegabook.common.enums.Permission;

import jakarta.validation.constraints.NotNull;

/**
 * @param storeId {@code null} hoặc rỗng = toàn chuỗi
 * @param grant   {@code true} = cộng thêm, {@code false} = trừ đi
 */
public record OverrideRequest(@NotNull(message = "Vui lòng chọn quyền") Permission permission, String storeId,
		boolean grant) {
}
