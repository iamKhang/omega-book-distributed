package com.omegabook.common.enums;

/** Loại sản phẩm. Thứ tự khớp ORDINAL của cột Product.type trong CSDL cũ (0 = sách, 1 = văn phòng phẩm). */
public enum ProductKind {
	BOOK("Sách"),
	STATIONERY("Văn phòng phẩm");

	private final String displayName;

	ProductKind(String displayName) {
		this.displayName = displayName;
	}

	public String displayName() {
		return displayName;
	}
}
