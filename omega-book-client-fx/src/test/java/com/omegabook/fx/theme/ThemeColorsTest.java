package com.omegabook.fx.theme;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import javafx.scene.paint.Color;

/** Bảng màu: đọc mặc định, ghi đè, màu sai, màu tự tính, mẫu có sẵn, độ tương phản. */
class ThemeColorsTest {

	private static final Map<String, String> DEFAULTS = ThemeFile.defaults();

	@Test
	void defaultsDefineEveryBaseTokenInBothModes() {
		ThemeColors colors = ThemeColors.of(DEFAULTS);
		for (ThemeMode mode : ThemeMode.values()) {
			for (Token token : Token.values()) {
				assertNotEquals(ThemeColors.MISSING, colors.color(mode, token), "thiếu " + token.key(mode));
				if (token.derivedFrom().isEmpty()) {
					assertTrue(DEFAULTS.containsKey(token.key(mode)), "file mặc định thiếu " + token.key(mode));
				}
			}
		}
	}

	@Test
	void defaultsPassEveryContrastCheck() {
		ThemeColors colors = ThemeColors.of(DEFAULTS);
		for (ThemeMode mode : ThemeMode.values()) {
			assertEquals(List.of(), colors.contrastWarnings(mode).stream().map(ThemeColors.ContrastWarning::message)
					.toList(), "chế độ " + mode);
		}
		for (ThemePreset preset : ThemePreset.values()) {
			ThemeColors applied = preset.applyTo(colors);
			for (ThemeMode mode : ThemeMode.values()) {
				assertEquals(List.of(), applied.contrastWarnings(mode).stream()
						.map(ThemeColors.ContrastWarning::message).toList(), preset + " / " + mode);
			}
		}
	}

	@Test
	void userOverridesReplaceDefaultsOfTheirModeOnly() {
		ThemeColors colors = ThemeColors.of(DEFAULTS,
				Map.of("light.app.background", "#ff0000", " dark.accent ", "rgb(0, 128, 255)"), w -> {
				});
		assertEquals(Color.web("#ff0000"), colors.color(ThemeMode.LIGHT, Token.APP_BACKGROUND));
		assertEquals(Color.web(DEFAULTS.get("dark.app.background")), colors.color(ThemeMode.DARK, Token.APP_BACKGROUND));
		assertEquals(Color.rgb(0, 128, 255), colors.color(ThemeMode.DARK, Token.ACCENT));
		assertTrue(colors.isOverridden(ThemeMode.LIGHT, Token.APP_BACKGROUND));
		assertFalse(colors.isOverridden(ThemeMode.LIGHT, Token.ACCENT));
		assertTrue(colors.style(ThemeMode.LIGHT).contains("-ob-app-bg: #FF0000;"), colors.style(ThemeMode.LIGHT));
	}

	@Test
	void invalidValuesAndUnknownKeysAreIgnoredWithWarning() {
		List<String> warnings = new ArrayList<>();
		Map<String, String> user = new LinkedHashMap<>();
		user.put("light.app.background", "không-phải-màu");
		user.put("light.khong.co", "#000000");
		user.put("sepia.accent", "#000000");
		user.put("dark.surface", "");
		ThemeColors colors = ThemeColors.of(DEFAULTS, user, warnings::add);
		assertEquals(4, warnings.size(), warnings.toString());
		assertEquals(Color.web(DEFAULTS.get("light.app.background")),
				colors.color(ThemeMode.LIGHT, Token.APP_BACKGROUND));
		assertEquals(Color.web(DEFAULTS.get("dark.surface")), colors.color(ThemeMode.DARK, Token.SURFACE));
		assertTrue(colors.overrides().isEmpty());
	}

	@Test
	void derivedTokensFollowTheirSourceUnlessOverridden() {
		ThemeColors colors = ThemeColors.of(DEFAULTS);
		Color hoverBefore = colors.color(ThemeMode.LIGHT, Token.ACCENT_HOVER);
		ThemeColors green = colors.with(ThemeMode.LIGHT, Token.ACCENT, Color.web("#0F9D58"));
		assertNotEquals(hoverBefore, green.color(ThemeMode.LIGHT, Token.ACCENT_HOVER));
		ThemeColors fixed = green.with(ThemeMode.LIGHT, Token.ACCENT_HOVER, Color.web("#111111"));
		assertEquals(Color.web("#111111"), fixed.color(ThemeMode.LIGHT, Token.ACCENT_HOVER));
		assertEquals(colors.color(ThemeMode.LIGHT, Token.ACCENT), fixed.reset().color(ThemeMode.LIGHT, Token.ACCENT));
		assertTrue(fixed.reset(ThemeMode.LIGHT).overrides().isEmpty());
		assertEquals(Color.web("#0F9D58"), green.without(ThemeMode.DARK, Token.ACCENT).color(ThemeMode.LIGHT,
				Token.ACCENT));
	}

	@Test
	void presetReplacesPreviousChoices() {
		ThemeColors colors = ThemeColors.of(DEFAULTS).with(ThemeMode.LIGHT, Token.SUCCESS, Color.RED);
		ThemeColors warm = ThemePreset.WARM.applyTo(colors);
		assertFalse(warm.isOverridden(ThemeMode.LIGHT, Token.SUCCESS), "mẫu thay hẳn lựa chọn cũ");
		ThemePreset.WARM.colors().forEach((key, color) -> {
			var parsed = ThemeColors.parseKey(key).orElseThrow();
			assertEquals(color, warm.color(parsed.getKey(), parsed.getValue()), key);
		});
		assertTrue(ThemePreset.DEFAULT.applyTo(warm).overrides().isEmpty());
		assertEquals(ThemeMode.DARK, ThemePreset.DEEP_DARK.preferredMode().orElseThrow());
	}

	@Test
	void contrastFollowsWcagFormula() {
		assertEquals(21.0, Colors.contrast(Color.BLACK, Color.WHITE), 0.01);
		assertEquals(21.0, Colors.contrast(Color.WHITE, Color.BLACK), 0.01);
		assertEquals(1.0, Colors.contrast(Color.web("#777777"), Color.web("#777777")), 0.001);
		// #767676 trên trắng là mức xám nhạt nhất đạt AA (4,54:1).
		assertEquals(4.54, Colors.contrast(Color.web("#767676"), Color.WHITE), 0.01);

		ThemeColors poor = ThemeColors.of(DEFAULTS).with(ThemeMode.LIGHT, Token.TEXT_SECONDARY, Color.web("#BBBBBB"));
		List<ThemeColors.ContrastWarning> warnings = poor.contrastWarnings(ThemeMode.LIGHT);
		assertFalse(warnings.isEmpty());
		assertTrue(warnings.get(0).message().contains("Chữ phụ"), warnings.get(0).message());
		assertTrue(warnings.get(0).message().contains("4,5:1"), warnings.get(0).message());
		assertTrue(poor.contrastWarnings(ThemeMode.DARK).isEmpty());
	}

	@Test
	void colorParsingAcceptsCssFormsAndRejectsGarbage() {
		assertEquals(Color.web("#4F46E5"), Colors.parse(" #4f46e5 ").orElseThrow());
		assertTrue(Colors.parse("red").isPresent());
		assertTrue(Colors.parse("#1018281F").isPresent());
		assertTrue(Colors.parse("#12").isEmpty());
		assertTrue(Colors.parse(null).isEmpty());
		assertEquals("#4F46E5", Colors.hex(Color.web("#4F46E5")));
	}
}
