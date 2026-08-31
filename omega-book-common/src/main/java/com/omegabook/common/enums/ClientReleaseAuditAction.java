package com.omegabook.common.enums;

/** Việc ghi trong nhật ký phiên bản máy quầy. Tên hằng lưu trong CSDL (bảng ClientReleaseAudit). */
public enum ClientReleaseAuditAction {
	UPLOADED("Tải lên"),
	PUBLISHED("Phát hành"),
	WITHDRAWN("Thu hồi"),
	DELETED("Xoá bản nháp"),
	MINIMUM_CHANGED("Đổi phiên bản tối thiểu");

	private final String displayName;

	ClientReleaseAuditAction(String displayName) {
		this.displayName = displayName;
	}

	public String displayName() {
		return displayName;
	}
}
