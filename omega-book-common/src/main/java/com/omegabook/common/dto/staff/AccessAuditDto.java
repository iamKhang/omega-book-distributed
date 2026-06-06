package com.omegabook.common.dto.staff;

import java.time.LocalDateTime;

import com.omegabook.common.enums.AccessAuditAction;

/**
 * Một dòng nhật ký phân quyền.
 *
 * @param actorId mã người thực hiện ({@code null} khi do hệ thống, ví dụ gán Quản trị lần đầu)
 * @param detail  nội dung thay đổi, dạng đọc được
 */
public record AccessAuditDto(long id, LocalDateTime at, String actorId, String actorName, AccessAuditAction action,
		String employeeId, String employeeName, String roleId, String roleName, String detail) {
}
