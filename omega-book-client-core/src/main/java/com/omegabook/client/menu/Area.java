package com.omegabook.client.menu;

/** Nhóm nghiệp vụ của các chức năng, theo thứ tự hiện trên thanh menu của client JavaFX. */
public enum Area {
	SALES("Bán hàng"),
	CATALOG("Hàng hoá"),
	PURCHASING("Nhập hàng"),
	INVENTORY("Kho"),
	CASH("Quỹ tiền mặt"),
	REPORTS("Thống kê"),
	STAFF("Nhân sự"),
	SYSTEM("Quản trị hệ thống");

	private final String displayName;

	Area(String displayName) {
		this.displayName = displayName;
	}

	public String displayName() {
		return displayName;
	}
}
