package com.omegabook.fx.theme;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javafx.scene.paint.Color;

/** File màu của người dùng: ghi, đọc lại, file hỏng không làm hỏng ứng dụng. */
class ThemeFileTest {

	@TempDir
	Path dir;

	@Test
	void savedColorsAreLoadedBack() throws Exception {
		Path file = dir.resolve("sub").resolve("theme.properties");
		ThemeColors colors = ThemeFile.load(file).with(ThemeMode.DARK, Token.SIDEBAR_BACKGROUND, Color.web("#0A0B0C"));
		ThemeFile.save(file, colors.overrides());
		assertTrue(Files.readString(file, StandardCharsets.UTF_8).contains("dark.sidebar.background=#0A0B0C"));
		ThemeColors loaded = ThemeFile.load(file);
		assertEquals(Color.web("#0A0B0C"), loaded.color(ThemeMode.DARK, Token.SIDEBAR_BACKGROUND));
		assertEquals(colors.overrides(), loaded.overrides());

		ThemeFile.save(file, loaded.reset().overrides());
		assertFalse(Files.exists(file), "không còn màu tự chọn thì xoá file");
	}

	@Test
	void missingOrBrokenFileFallsBackToDefaults() throws Exception {
		assertTrue(ThemeFile.load(dir.resolve("chua-co.properties")).overrides().isEmpty());
		Path broken = dir.resolve("broken.properties");
		Files.writeString(broken, "light.accent=\\uZZZZ\nlight.surface=#zzzzzz\nlight.border=#010203\n");
		ThemeColors colors = ThemeFile.load(broken);
		assertEquals(ThemeFile.load(dir.resolve("x")).color(ThemeMode.LIGHT, Token.SURFACE),
				colors.color(ThemeMode.LIGHT, Token.SURFACE));
		Path folder = Files.createDirectory(dir.resolve("la-thu-muc"));
		assertTrue(ThemeFile.load(folder).overrides().isEmpty());
	}
}
