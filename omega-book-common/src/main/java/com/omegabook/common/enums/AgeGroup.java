package com.omegabook.common.enums;

/**
 * Nhóm tuổi dùng để lọc khách hàng. Các nhóm không chồng nhau (hệ thống cũ xếp
 * khách 18 tuổi vào cả hai nhóm đầu, khách 40 tuổi vào cả hai nhóm sau).
 */
public enum AgeGroup {
	/** Dưới 18 tuổi. */
	UNDER_18("Dưới 18 tuổi"),
	/** Từ 18 đến 40 tuổi (tính cả 18 và 40). */
	FROM_18_TO_40("Từ 18 đến 40 tuổi"),
	/** Trên 40 tuổi. */
	OVER_40("Trên 40 tuổi");

	private final String displayName;

	AgeGroup(String displayName) {
		this.displayName = displayName;
	}

	public String displayName() {
		return displayName;
	}
}
