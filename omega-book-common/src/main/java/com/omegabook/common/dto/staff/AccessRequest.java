package com.omegabook.common.dto.staff;

import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

/** Toàn bộ phân công và quyền lẻ mới của một nhân viên (thay cho bộ cũ). */
public record AccessRequest(@NotNull(message = "Thiếu danh sách phân công") List<@Valid AssignmentRequest> assignments,
		@NotNull(message = "Thiếu danh sách quyền lẻ") List<@Valid OverrideRequest> overrides) {
}
