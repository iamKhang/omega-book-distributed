package com.omegabook.common.enums;

/** Loại văn phòng phẩm. Thứ tự khớp ORDINAL của cột Product.stationeryType trong CSDL cũ. */
public enum StationeryType {
	PEN("Bút - viết"),
	SCHOOL_SUPPLIES("Dụng cụ học sinh"),
	OFFICE_SUPPLIES("Dụng cụ văn phòng"),
	DRAWING_TOOLS("Dụng cụ vẽ"),
	PAPER_PRODUCTS("Sản phẩm về giấy"),
	OTHER_PRODUCTS("Sản phẩm khác");

	private final String displayName;

	StationeryType(String displayName) {
		this.displayName = displayName;
	}

	public String displayName() {
		return displayName;
	}
}
