package com.omegabook.common.enums;

/** Loại thay đổi trong nhật ký phân quyền. */
public enum AccessAuditAction {
	ROLE_CREATED("Tạo vai trò"),
	ROLE_UPDATED("Sửa vai trò"),
	ROLE_DELETED("Xoá vai trò"),
	ACCESS_CHANGED("Đổi phân công, quyền lẻ"),
	EMPLOYEE_CREATED("Thêm nhân viên"),
	EMPLOYEE_UPDATED("Sửa hồ sơ nhân viên"),
	EMPLOYEE_DEACTIVATED("Cho thôi việc"),
	EMPLOYEE_REACTIVATED("Cho làm việc lại"),
	PASSWORD_RESET("Đặt lại mật khẩu"),
	BOOTSTRAP_ADMIN("Gán Quản trị lần đầu");

	private final String displayName;

	AccessAuditAction(String displayName) {
		this.displayName = displayName;
	}

	public String displayName() {
		return displayName;
	}
}
