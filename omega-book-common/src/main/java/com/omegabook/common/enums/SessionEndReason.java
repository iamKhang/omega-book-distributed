package com.omegabook.common.enums;

/** Cách một phiên đăng nhập kết thúc. */
public enum SessionEndReason {
	LOGOUT("Đăng xuất"),
	REPLACED("Đăng nhập ở máy khác"),
	ENDED_BY_MANAGER("Quản lý đăng xuất từ xa"),
	ACCOUNT_CHANGED("Thôi việc hoặc đặt lại mật khẩu"),
	EXPIRED("Hết hạn");

	private final String displayName;

	SessionEndReason(String displayName) {
		this.displayName = displayName;
	}

	public String displayName() {
		return displayName;
	}
}
