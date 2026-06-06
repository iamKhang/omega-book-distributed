package com.omegabook.common.dto.staff;

import jakarta.validation.constraints.NotBlank;

/** @param storeId {@code null} hoặc rỗng = toàn chuỗi */
public record AssignmentRequest(@NotBlank(message = "Vui lòng chọn vai trò") String roleId, String storeId) {
}
