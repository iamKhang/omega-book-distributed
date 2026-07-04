package com.omegabook.common.enums;

/** Giới tính. CSDL cũ lưu dạng bit: 1 = nam, 0 = nữ. */
public enum Gender {
	MALE("Nam"),
	FEMALE("Nữ");

	private final String displayName;

	Gender(String displayName) {
		this.displayName = displayName;
	}

	public String displayName() {
		return displayName;
	}

	public static Gender fromLegacy(boolean male) {
		return male ? MALE : FEMALE;
	}

	public boolean isMale() {
		return this == MALE;
	}
}
