package com.omegabook.common.dto.staff;

import java.util.Set;

import com.omegabook.common.enums.Permission;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record RoleRequest(
		@NotBlank(message = "Tên vai trò không được để trống") @Size(max = 100, message = "Tên vai trò tối đa 100 kí tự") String name,
		@Size(max = 500, message = "Mô tả tối đa 500 kí tự") String description,
		@NotNull(message = "Danh sách quyền không được để trống") Set<Permission> permissions) {
}
