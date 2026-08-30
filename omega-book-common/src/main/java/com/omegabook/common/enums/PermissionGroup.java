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
	REPORTS("Thống kê"),
	STAFF("Nhân sự, phân quyền"),
	SYSTEM("Quản trị hệ thống");

	private final String displayName;

	PermissionGroup(String displayName) {
		this.displayName = displayName;
	}

	public String displayName() {
		return displayName;
	}
}
