package com.omegabook.common.enums;

/** Thao tác trong nhật ký cửa hàng. */
public enum StoreAuditAction {
	CREATED("Thêm cửa hàng"),
	UPDATED("Sửa thông tin"),
	DEACTIVATED("Ngừng hoạt động"),
	REACTIVATED("Hoạt động lại");

	private final String displayName;

	StoreAuditAction(String displayName) {
		this.displayName = displayName;
	}

	public String displayName() {
		return displayName;
	}
}
