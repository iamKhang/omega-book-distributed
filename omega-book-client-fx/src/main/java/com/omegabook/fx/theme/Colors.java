package com.omegabook.fx.theme;

import java.util.Locale;
import java.util.Optional;

import javafx.scene.paint.Color;

/** Đọc, ghi, trộn màu và tính độ tương phản (WCAG 2.1). Không cần JavaFX đang chạy. */
public final class Colors {

	/** Tỉ lệ tương phản tối thiểu của chữ thường theo WCAG AA. */
	public static final double AA = 4.5;

	private Colors() {
	}

	/**
	 * Đọc một màu: {@code #RGB}, {@code #RRGGBB}, {@code #RRGGBBAA}, {@code rgb(...)}, {@code rgba(...)} hoặc tên màu
	 * CSS. Rỗng nếu không hợp lệ.
	 */
	public static Optional<Color> parse(String value) {
		if (value == null || value.isBlank()) {
			return Optional.empty();
		}
		try {
			return Optional.of(Color.web(value.trim()));
		} catch (IllegalArgumentException e) {
			return Optional.empty();
		}
	}

	/** {@code #RRGGBB}, hoặc {@code #RRGGBBAA} khi màu trong suốt một phần. */
	public static String hex(Color color) {
		String rgb = String.format(Locale.ROOT, "#%02X%02X%02X", channel(color.getRed()), channel(color.getGreen()),
				channel(color.getBlue()));
		return color.getOpacity() >= 1 ? rgb : rgb + String.format(Locale.ROOT, "%02X", channel(color.getOpacity()));
	}

	/** Viết cho CSS của JavaFX: {@code #RRGGBB} hoặc {@code rgba(r, g, b, a)}. */
	public static String css(Color color) {
		if (color.getOpacity() >= 1) {
			return hex(color);
		}
		return String.format(Locale.ROOT, "rgba(%d, %d, %d, %.3f)", channel(color.getRed()), channel(color.getGreen()),
				channel(color.getBlue()), color.getOpacity());
	}

	private static int channel(double value) {
		return (int) Math.round(Math.max(0, Math.min(1, value)) * 255);
	}

	/** Trộn: {@code weight} phần {@code a} với {@code 1 - weight} phần {@code b}. */
	public static Color mix(Color a, Color b, double weight) {
		double w = Math.max(0, Math.min(1, weight));
		return new Color(a.getRed() * w + b.getRed() * (1 - w), a.getGreen() * w + b.getGreen() * (1 - w),
				a.getBlue() * w + b.getBlue() * (1 - w), a.getOpacity() * w + b.getOpacity() * (1 - w));
	}

	public static Color withOpacity(Color color, double opacity) {
		return new Color(color.getRed(), color.getGreen(), color.getBlue(), opacity);
	}

	/** Độ sáng tương đối theo WCAG (0 đen, 1 trắng). */
	public static double luminance(Color color) {
		return 0.2126 * linear(color.getRed()) + 0.7152 * linear(color.getGreen()) + 0.0722 * linear(color.getBlue());
	}

	private static double linear(double channel) {
		return channel <= 0.04045 ? channel / 12.92 : Math.pow((channel + 0.055) / 1.055, 2.4);
	}

	/** Tỉ lệ tương phản giữa hai màu (1 tới 21). Màu trong suốt được tính như đã đặt lên {@code background}. */
	public static double contrast(Color foreground, Color background) {
		Color fg = foreground.getOpacity() >= 1 ? foreground
				: mix(withOpacity(foreground, 1), background, foreground.getOpacity());
		double a = luminance(fg);
		double b = luminance(background);
		return (Math.max(a, b) + 0.05) / (Math.min(a, b) + 0.05);
	}

	/** Màu tối hay sáng (để chọn chữ trắng hay đen đặt lên trên). */
	public static boolean isDark(Color color) {
		return luminance(color) < 0.18;
	}
}
