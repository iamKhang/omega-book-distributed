package com.omegabook.common.enums;

/** Phạm vi hiệu lực của một quyền. */
public enum PermissionScope {
	/** Dữ liệu dùng chung cả chuỗi: có quyền ở bất kỳ phân công nào là có. */
	CHAIN("Toàn chuỗi"),
	/** Xem, duyệt chứng từ: chỉ có hiệu lực tại cửa hàng được phân công. */
	STORE("Theo cửa hàng"),
	/** Tác nghiệp: chỉ làm ở cửa hàng gốc của nhân viên, và phải có quyền tại đó. */
	HOME("Tại cửa hàng gốc");

	private final String displayName;

	PermissionScope(String displayName) {
		this.displayName = displayName;
	}

	public String displayName() {
		return displayName;
	}
}
