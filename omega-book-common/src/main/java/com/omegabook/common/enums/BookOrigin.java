package com.omegabook.common.enums;

/** Nguồn gốc sách. Thứ tự khớp ORDINAL của cột Product.bookOrigin (0 = trong nước, 1 = ngoại văn). */
public enum BookOrigin {
	LOCAL("Trong nước"),
	FOREIGN("Ngoài nước");

	private final String displayName;

	BookOrigin(String displayName) {
		this.displayName = displayName;
	}

	public String displayName() {
		return displayName;
	}
}
