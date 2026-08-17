package com.omegabook.fx.theme;

/** Chế độ sáng/tối. {@link #prefix()} là tiền tố của khoá màu trong file theme (ví dụ {@code light.accent}). */
public enum ThemeMode {
	LIGHT("Sáng", "light"),
	DARK("Tối", "dark");

	private final String displayName;
	private final String prefix;

	ThemeMode(String displayName, String prefix) {
		this.displayName = displayName;
		this.prefix = prefix;
	}

	public String displayName() {
		return displayName;
	}

	public String prefix() {
		return prefix;
	}

	public ThemeMode other() {
		return this == LIGHT ? DARK : LIGHT;
	}
}
