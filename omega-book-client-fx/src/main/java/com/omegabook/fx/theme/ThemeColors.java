package com.omegabook.fx.theme;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.function.Consumer;

import javafx.scene.paint.Color;

/**
 * Bảng màu đã tính xong: mặc định (file trong jar), ghi đè của người dùng (file trong thư mục người dùng hoặc trang
 * "Giao diện"), rồi màu tự tính. Bất biến; các hàm {@code with...} trả về bản mới. Không cần JavaFX đang chạy.
 */
public final class ThemeColors {

	/** Màu khi thiếu cả mặc định lẫn cách tính: hồng tím để dễ thấy chỗ thiếu. */
	static final Color MISSING = Color.MAGENTA;

	/** Một cặp chữ/nền cần đủ tương phản. */
	public record ContrastCheck(String description, Token foreground, Token background, double minimum) {
	}

	/** Các cặp được kiểm tra trên trang "Giao diện". */
	public static final List<ContrastCheck> CHECKS = List.of(
			new ContrastCheck("Chữ chính trên nền ứng dụng", Token.TEXT_PRIMARY, Token.APP_BACKGROUND, Colors.AA),
			new ContrastCheck("Chữ phụ trên nền ứng dụng", Token.TEXT_SECONDARY, Token.APP_BACKGROUND, Colors.AA),
			new ContrastCheck("Chữ chính trên bề mặt thẻ", Token.TEXT_PRIMARY, Token.SURFACE, Colors.AA),
			new ContrastCheck("Chữ phụ trên bề mặt thẻ", Token.TEXT_SECONDARY, Token.SURFACE, Colors.AA),
			new ContrastCheck("Chữ thanh bên", Token.SIDEBAR_TEXT, Token.SIDEBAR_BACKGROUND, Colors.AA),
			new ContrastCheck("Chữ chính trên thanh trên", Token.TEXT_PRIMARY, Token.TOPBAR_BACKGROUND, Colors.AA),
			new ContrastCheck("Chữ trên nút màu nhấn", Token.ACCENT_TEXT, Token.ACCENT, Colors.AA),
			new ContrastCheck("Màu nhấn trên bề mặt thẻ (liên kết, viền ô đang chọn)", Token.ACCENT, Token.SURFACE, 3.0));

	/** Một cặp không đạt. */
	public record ContrastWarning(ContrastCheck check, double ratio) {

		public String message() {
			return String.format(java.util.Locale.ROOT, "%s: tương phản %.1f:1, cần tối thiểu %.1f:1",
					check.description(), ratio, check.minimum()).replace('.', ',');
		}
	}

	private final Map<String, Color> defaults;
	private final Map<String, Color> overrides;

	private ThemeColors(Map<String, Color> defaults, Map<String, Color> overrides) {
		this.defaults = Collections.unmodifiableMap(new TreeMap<>(defaults));
		this.overrides = Collections.unmodifiableMap(new TreeMap<>(overrides));
	}

	/**
	 * @param defaults  khoá đầy đủ ({@code light.accent}) và màu dạng chữ, từ file mặc định
	 * @param overrides như trên, từ file của người dùng
	 * @param warnings  nhận thông báo về khoá lạ, màu sai (bị bỏ qua, không làm hỏng ứng dụng)
	 */
	public static ThemeColors of(Map<String, String> defaults, Map<String, String> overrides,
			Consumer<String> warnings) {
		return new ThemeColors(parse(defaults, "mặc định", warnings), parse(overrides, "người dùng", warnings));
	}

	public static ThemeColors of(Map<String, String> defaults) {
		return of(defaults, Map.of(), warning -> {
		});
	}

	private static Map<String, Color> parse(Map<String, String> values, String source, Consumer<String> warnings) {
		Map<String, Color> result = new LinkedHashMap<>();
		values.forEach((key, value) -> {
			String trimmed = key.trim();
			if (parseKey(trimmed).isEmpty()) {
				warnings.accept("Bỏ qua khoá màu không có (" + source + "): " + trimmed);
				return;
			}
			Optional<Color> color = Colors.parse(value);
			if (color.isEmpty()) {
				warnings.accept("Bỏ qua màu không hợp lệ (" + source + "): " + trimmed + "=" + value);
				return;
			}
			result.put(trimmed, color.get());
		});
		return result;
	}

	/** Chế độ và token của một khoá đầy đủ, rỗng nếu khoá không đúng dạng {@code light|dark.<key>}. */
	public static Optional<Map.Entry<ThemeMode, Token>> parseKey(String fullKey) {
		for (ThemeMode mode : ThemeMode.values()) {
			String prefix = mode.prefix() + ".";
			if (fullKey.startsWith(prefix)) {
				return Token.byKey(fullKey.substring(prefix.length())).map(token -> Map.entry(mode, token));
			}
		}
		return Optional.empty();
	}

	/** Màu của một token ở một chế độ. */
	public Color color(ThemeMode mode, Token token) {
		return resolve(mode, token, 0);
	}

	private Color resolve(ThemeMode mode, Token token, int depth) {
		String key = token.key(mode);
		Color value = overrides.get(key);
		if (value == null) {
			value = defaults.get(key);
		}
		if (value != null) {
			return value;
		}
		if (depth < 4 && token.derivedFrom().isPresent()) {
			Token.Derivation derivation = token.derivedFrom().get();
			Color from = resolve(mode, Token.byKey(derivation.from()).orElseThrow(), depth + 1);
			Color with = resolve(mode, Token.byKey(derivation.with()).orElseThrow(), depth + 1);
			return Colors.mix(from, Colors.withOpacity(with, 1), derivation.weight());
		}
		return MISSING;
	}

	/** Có ghi đè của người dùng cho token này không. */
	public boolean isOverridden(ThemeMode mode, Token token) {
		return overrides.containsKey(token.key(mode));
	}

	/** Bản mới với một màu ghi đè. */
	public ThemeColors with(ThemeMode mode, Token token, Color color) {
		Map<String, Color> copy = new TreeMap<>(overrides);
		copy.put(token.key(mode), color);
		return new ThemeColors(defaults, copy);
	}

	/** Bản mới bỏ ghi đè của một màu (về mặc định). */
	public ThemeColors without(ThemeMode mode, Token token) {
		Map<String, Color> copy = new TreeMap<>(overrides);
		copy.remove(token.key(mode));
		return new ThemeColors(defaults, copy);
	}

	/** Bản mới thêm các ghi đè ({@code light.accent → màu}), ghi đè cũ trùng khoá bị thay. */
	public ThemeColors withAll(Map<String, Color> values) {
		Map<String, Color> copy = new TreeMap<>(overrides);
		copy.putAll(values);
		return new ThemeColors(defaults, copy);
	}

	/** Bản mới không còn ghi đè nào (màu mặc định). */
	public ThemeColors reset() {
		return new ThemeColors(defaults, Map.of());
	}

	/** Bản mới chỉ bỏ ghi đè của một chế độ. */
	public ThemeColors reset(ThemeMode mode) {
		Map<String, Color> copy = new TreeMap<>(overrides);
		copy.keySet().removeIf(key -> key.startsWith(mode.prefix() + "."));
		return new ThemeColors(defaults, copy);
	}

	/** Các ghi đè của người dùng (khoá đầy đủ, theo thứ tự chữ cái): nội dung file của người dùng. */
	public Map<String, Color> overrides() {
		return overrides;
	}

	/** Mọi màu của một chế độ (đã tính), theo thứ tự khai báo token. */
	public Map<Token, Color> palette(ThemeMode mode) {
		Map<Token, Color> result = new EnumMap<>(Token.class);
		for (Token token : Token.values()) {
			result.put(token, color(mode, token));
		}
		return result;
	}

	/** Các cặp chữ/nền dưới ngưỡng WCAG của một chế độ. */
	public List<ContrastWarning> contrastWarnings(ThemeMode mode) {
		List<ContrastWarning> result = new ArrayList<>();
		for (ContrastCheck check : CHECKS) {
			double ratio = Colors.contrast(color(mode, check.foreground()), color(mode, check.background()));
			if (ratio < check.minimum()) {
				result.add(new ContrastWarning(check, ratio));
			}
		}
		return result;
	}

	/**
	 * Khai báo CSS đặt lên gốc của mỗi cửa sổ: biến {@code -ob-*} của ứng dụng và các biến {@code -color-*} của
	 * AtlantaFX lấy theo cùng bảng màu, để control có sẵn (nút, ô nhập, bảng) cũng đổi theo.
	 */
	public String style(ThemeMode mode) {
		Map<Token, Color> p = palette(mode);
		StringBuilder css = new StringBuilder();
		for (Token token : Token.values()) {
			declare(css, token.cssVar(), p.get(token));
		}
		declare(css, "-color-bg-default", p.get(Token.SURFACE));
		declare(css, "-color-bg-overlay", p.get(Token.SURFACE));
		declare(css, "-color-bg-subtle", p.get(Token.SURFACE_MUTED));
		declare(css, "-color-bg-inset", p.get(Token.APP_BACKGROUND));
		declare(css, "-color-fg-default", p.get(Token.TEXT_PRIMARY));
		declare(css, "-color-fg-muted", p.get(Token.TEXT_SECONDARY));
		declare(css, "-color-fg-subtle", p.get(Token.TEXT_SECONDARY));
		declare(css, "-color-fg-emphasis", p.get(Token.ACCENT_TEXT));
		declare(css, "-color-border-default", p.get(Token.BORDER));
		declare(css, "-color-border-muted", p.get(Token.BORDER));
		declare(css, "-color-border-subtle", p.get(Token.BORDER));
		declare(css, "-color-shadow-default", p.get(Token.SHADOW));
		status(css, "accent", p.get(Token.ACCENT), p.get(Token.ACCENT_SUBTLE));
		status(css, "success", p.get(Token.SUCCESS), p.get(Token.SUCCESS_SUBTLE));
		status(css, "warning", p.get(Token.WARNING), p.get(Token.WARNING_SUBTLE));
		status(css, "danger", p.get(Token.DANGER), p.get(Token.DANGER_SUBTLE));
		declare(css, "-color-neutral-emphasis", p.get(Token.NEUTRAL));
		declare(css, "-color-neutral-subtle", p.get(Token.NEUTRAL_SUBTLE));
		declare(css, "-color-neutral-muted", Colors.withOpacity(p.get(Token.NEUTRAL), 0.25));
		return css.toString();
	}

	private static void status(StringBuilder css, String name, Color color, Color subtle) {
		declare(css, "-color-" + name + "-fg", color);
		declare(css, "-color-" + name + "-emphasis", color);
		declare(css, "-color-" + name + "-muted", Colors.withOpacity(color, 0.4));
		declare(css, "-color-" + name + "-subtle", subtle);
	}

	private static void declare(StringBuilder css, String name, Color color) {
		css.append(name).append(": ").append(Colors.css(color)).append("; ");
	}
}
