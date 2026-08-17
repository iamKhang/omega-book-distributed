package com.omegabook.fx.theme;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.testfx.api.FxRobot;

import com.omegabook.fx.screens.dev.GalleryPage;
import com.omegabook.fx.screens.settings.AppearancePage;
import com.omegabook.fx.testing.Fx;
import com.omegabook.fx.testing.TestStage;

import javafx.scene.Parent;
import javafx.scene.control.ColorPicker;
import javafx.scene.control.Label;
import javafx.scene.layout.Region;
import javafx.scene.paint.Color;

/** Đổi màu trên giao diện: biến màu trên gốc cửa sổ, trang "Giao diện", trang mẫu hai chế độ. */
class ThemeFxTest {

	private final FxRobot robot = new FxRobot();

	@BeforeAll
	static void toolkit() {
		Fx.start();
	}

	@AfterEach
	void restore() throws Exception {
		Files.deleteIfExists(Theme.userFile());
		Fx.run(() -> {
			Theme.revert();
			Theme.setMode(ThemeMode.LIGHT);
		});
	}

	@Test
	void changingBackgroundTokenUpdatesSceneRootAndPaintsWindow() {
		try (TestStage window = TestStage.show(() -> new Label("Nội dung"))) {
			Parent root = Fx.call(() -> window.stage().getScene().getRoot());
			Fx.run(() -> Theme.preview(Theme.colors().with(ThemeMode.LIGHT, Token.APP_BACKGROUND,
					Color.web("#123456"))));
			assertTrue(Fx.call(root::getStyle).contains("-ob-app-bg: #123456;"), Fx.call(root::getStyle));
			assertTrue(Fx.call(root::getStyle).contains("-color-bg-inset: #123456;"));
			Fx.run(root::applyCss);
			assertEquals(Color.web("#123456"),
					Fx.call(() -> ((Region) root).getBackground().getFills().get(0).getFill()));

			Fx.run(() -> Theme.setMode(ThemeMode.DARK));
			assertFalse(Fx.call(root::getStyle).contains("#123456"), "màu tự chọn chỉ của chế độ sáng");
			assertTrue(Fx.call(() -> root.getPseudoClassStates().contains(Theme.DARK)));
		}
	}

	@Test
	void appearancePagePreviewsSavesAndResetsColors() throws Exception {
		try (TestStage window = TestStage.show(AppearancePage::new)) {
			AppearancePage page = window.content();
			ColorPicker background = robot.lookup("#color-app-background").queryAs(ColorPicker.class);
			assertEquals(Fx.call(() -> Theme.colors().color(ThemeMode.LIGHT, Token.APP_BACKGROUND)),
					Fx.call(background::getValue));

			Fx.run(() -> background.setValue(Color.web("#EEF2FF")));
			assertEquals(Color.web("#EEF2FF"), Fx.call(() -> Theme.colors().color(ThemeMode.LIGHT,
					Token.APP_BACKGROUND)));
			assertTrue(Fx.call(page::isDirty));

			robot.clickOn("#appearance-save");
			Fx.waitUntil("lưu xong", () -> !page.isDirty());
			String saved = Files.readString(Theme.userFile());
			assertTrue(saved.contains("light.app.background=#EEF2FF"), saved);

			// Màu kém tương phản thì cảnh báo
			ColorPicker secondary = robot.lookup("#color-text-secondary").queryAs(ColorPicker.class);
			Fx.run(() -> secondary.setValue(Color.web("#DDDDDD")));
			assertFalse(robot.lookup(".contrast-warning").queryAll().isEmpty());

			robot.clickOn("#preset-CALM");
			assertEquals(ThemePreset.CALM.colors().get("light.accent"),
					Fx.call(() -> Theme.colors().color(ThemeMode.LIGHT, Token.ACCENT)));
			assertEquals(ThemePreset.CALM.colors().get("light.accent"),
					Fx.call(() -> robot.lookup("#color-accent").queryAs(ColorPicker.class).getValue()));
			assertTrue(robot.lookup(".contrast-warning").queryAll().isEmpty());

			robot.clickOn("#preset-DEEP_DARK");
			assertEquals(ThemeMode.DARK, Fx.call(Theme::mode));

			Fx.run(() -> Theme.preview(Theme.colors().reset()));
			assertTrue(Fx.call(() -> Theme.colors().overrides().isEmpty()));
			robot.clickOn("#appearance-save");
			Fx.waitUntil("lưu mặc định", () -> !page.isDirty());
			assertFalse(Files.exists(Theme.userFile()), "về mặc định hết thì không còn file màu");
		}
	}

	@Test
	void galleryShowsBothModesSideBySide() {
		try (TestStage window = TestStage.show(GalleryPage::new)) {
			Region light = robot.lookup("#gallery-light").queryAs(Region.class);
			Region dark = robot.lookup("#gallery-dark").queryAs(Region.class);
			ThemeColors colors = Fx.call(Theme::colors);
			Fx.run(() -> {
				light.applyCss();
				dark.applyCss();
			});
			assertEquals(colors.color(ThemeMode.LIGHT, Token.APP_BACKGROUND),
					Fx.call(() -> light.getBackground().getFills().get(0).getFill()));
			assertEquals(colors.color(ThemeMode.DARK, Token.APP_BACKGROUND),
					Fx.call(() -> dark.getBackground().getFills().get(0).getFill()));
			Fx.run(() -> Theme.preview(Theme.colors().with(ThemeMode.DARK, Token.APP_BACKGROUND, Color.web("#000000"))));
			assertTrue(Fx.call(dark::getStyle).contains("-ob-app-bg: #000000;"));
		}
	}
}
