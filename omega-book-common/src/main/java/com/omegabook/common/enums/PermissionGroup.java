package com.omegabook.common.enums;

/** Nhóm quyền, dùng để sắp xếp bảng phân quyền trên giao diện. */
public enum PermissionGroup {
	SALES("Bán hàng"),
	ORDERS("Hoá đơn, đổi trả"),
	CATALOG("Danh mục"),
	PROMOTION("Khuyến mãi"),
	PURCHASING("Nhập hàng"),
	INVENTORY("Kho"),
	CASH("Quỹ tiền mặt"),
	STAFF("Nhân sự, phân quyền"),
	LEGACY("Màn hình cũ (chỉ chặn ở menu)");

	private final String displayName;

	PermissionGroup(String displayName) {
		this.displayName = displayName;
	}

	public String displayName() {
		return displayName;
	}
}
