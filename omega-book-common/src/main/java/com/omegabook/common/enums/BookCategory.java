package com.omegabook.common.enums;

/** Thể loại sách. Thứ tự khớp ORDINAL của cột Product.bookCategory trong CSDL cũ. */
public enum BookCategory {
	LITERATURE("Văn học"),
	ECONOMICS("Kinh tế"),
	PSYCHOLOGY("Tâm lý - kỹ năng sống"),
	CHILDRENS_BOOK("Thiếu nhi"),
	PARENTING("Nuôi dạy con"),
	BIOGRAPHY("Tiểu sử - hồi ký"),
	TEXTBOOK_REFERENCE("Sách giáo khoa - tham khảo"),
	LANGUAGE_LEARNING("Sách học ngoại ngữ");

	private final String displayName;

	BookCategory(String displayName) {
		this.displayName = displayName;
	}

	public String displayName() {
		return displayName;
	}
}
