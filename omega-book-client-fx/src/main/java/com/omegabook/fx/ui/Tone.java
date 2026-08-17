package com.omegabook.fx.ui;

/** Sắc thái trạng thái thống nhất: nhãn, toast, hộp thoại, ô số liệu dùng chung (lớp CSS cùng tên). */
public enum Tone {
	NEUTRAL("neutral"),
	ACCENT("accent"),
	SUCCESS("success"),
	INFO("info"),
	WARNING("warning"),
	DANGER("danger");

	private final String styleClass;

	Tone(String styleClass) {
		this.styleClass = styleClass;
	}

	public String styleClass() {
		return styleClass;
	}

	static String[] allClasses() {
		Tone[] values = values();
		String[] classes = new String[values.length];
		for (int i = 0; i < values.length; i++) {
			classes[i] = values[i].styleClass;
		}
		return classes;
	}
}
