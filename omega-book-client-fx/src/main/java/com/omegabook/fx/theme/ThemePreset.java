package com.omegabook.fx.theme;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

import javafx.scene.paint.Color;

/**
 * Bộ màu có sẵn trên trang "Giao diện". Chọn một bộ là bỏ mọi màu tự chọn trước đó và đặt màu của bộ lên trên màu
 * mặc định (chưa lưu cho tới khi bấm "Lưu").
 */
public enum ThemePreset {
	DEFAULT("Mặc định", null),
	WARM("Ấm", null,
			"light.app.background", "#FAF6F0", "light.surface", "#FFFDF9", "light.surface.muted", "#F6F0E6",
			"light.sidebar.background", "#FFF8EF", "light.sidebar.text", "#4A3F33", "light.topbar.background",
			"#FFFDF9", "light.text.primary", "#1F1A14", "light.text.secondary", "#6B5E4E", "light.border", "#EADFCE",
			"light.accent", "#C2410C", "light.accent.text", "#FFFFFF",
			"dark.app.background", "#16130F", "dark.surface", "#201B16", "dark.surface.muted", "#2A241D",
			"dark.sidebar.background", "#1A1612", "dark.sidebar.text", "#D9CFC2", "dark.topbar.background", "#1A1612",
			"dark.text.primary", "#F1EBE3", "dark.text.secondary", "#B3A796", "dark.border", "#3A3128",
			"dark.accent", "#FB923C", "dark.accent.text", "#1F1207"),
	CALM("Xanh dịu", null,
			"light.app.background", "#F1F6F5", "light.surface", "#FFFFFF", "light.surface.muted", "#EAF2F0",
			"light.sidebar.background", "#FFFFFF", "light.sidebar.text", "#34504C", "light.topbar.background",
			"#FFFFFF", "light.text.primary", "#10201E", "light.text.secondary", "#4F6360", "light.border", "#D8E5E2",
			"light.accent", "#0F766E", "light.accent.text", "#FFFFFF",
			"dark.app.background", "#0E1615", "dark.surface", "#15201E", "dark.surface.muted", "#1C2927",
			"dark.sidebar.background", "#111B1A", "dark.sidebar.text", "#C2D6D3", "dark.topbar.background", "#111B1A",
			"dark.text.primary", "#E3EFED", "dark.text.secondary", "#9DB5B1", "dark.border", "#253634",
			"dark.accent", "#2DD4BF", "dark.accent.text", "#062421"),
	DEEP_DARK("Tối sâu", ThemeMode.DARK,
			"dark.app.background", "#07090C", "dark.surface", "#0F1216", "dark.surface.muted", "#161A20",
			"dark.sidebar.background", "#0A0C10", "dark.sidebar.text", "#C9CED6", "dark.topbar.background", "#0A0C10",
			"dark.text.primary", "#F2F4F7", "dark.text.secondary", "#9AA3AF", "dark.border", "#20252C",
			"dark.accent", "#A5B4FC", "dark.accent.text", "#0B0F2A");

	private final String displayName;
	private final ThemeMode preferredMode;
	private final Map<String, Color> values = new LinkedHashMap<>();

	ThemePreset(String displayName, ThemeMode preferredMode, String... keyValues) {
		this.displayName = displayName;
		this.preferredMode = preferredMode;
		for (int i = 0; i + 1 < keyValues.length; i += 2) {
			values.put(keyValues[i], Colors.parse(keyValues[i + 1]).orElseThrow());
		}
	}

	public String displayName() {
		return displayName;
	}

	/** Chế độ nên chuyển sang khi chọn bộ này (bộ chỉ có màu tối thì chuyển sang tối), rỗng: giữ nguyên. */
	public Optional<ThemeMode> preferredMode() {
		return Optional.ofNullable(preferredMode);
	}

	/** Màu của bộ (khoá đầy đủ). */
	public Map<String, Color> colors() {
		return Map.copyOf(values);
	}

	/** Bảng màu mới: mặc định của {@code colors} cộng màu của bộ này, bỏ mọi màu tự chọn. */
	public ThemeColors applyTo(ThemeColors colors) {
		return colors.reset().withAll(values);
	}

	@Override
	public String toString() {
		return displayName;
	}
}
