package com.omegabook.common.enums;

/** Trạng thái ca thu ngân của một quầy. */
public enum CashSessionStatus {
	OPEN("Đang mở"),
	CLOSED("Đã kết ca");

	private final String displayName;

	CashSessionStatus(String displayName) {
		this.displayName = displayName;
	}

	public String displayName() {
		return displayName;
	}
}
