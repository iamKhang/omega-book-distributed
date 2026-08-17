package com.omegabook.fx.theme;

import java.io.InputStream;
import java.util.logging.Level;
import java.util.logging.Logger;

import javafx.scene.text.Font;

/**
 * Font Inter 4.1 (SIL Open Font License 1.1, đủ dấu tiếng Việt), nằm trong jar {@code flatlaf-fonts-inter} (chỉ lấy
 * file font). Không nạp được thì CSS tự lùi về font hệ thống.
 */
public final class Fonts {

	public static final String FAMILY = "Inter";
	private static final Logger LOGGER = Logger.getLogger(Fonts.class.getName());
	private static final String DIR = "/com/formdev/flatlaf/fonts/inter/";
	private static final String[] FILES = { "Inter-Regular.otf", "Inter-SemiBold.otf", "Inter-Bold.otf",
			"Inter-Italic.otf", "Inter-Light.otf" };
	private static boolean loaded;

	private Fonts() {
	}

	/** Nạp font (gọi một lần trước khi dựng giao diện); {@code false} nếu không nạp được file nào. */
	public static synchronized boolean load() {
		if (loaded) {
			return true;
		}
		int count = 0;
		for (String file : FILES) {
			try (InputStream in = Fonts.class.getResourceAsStream(DIR + file)) {
				if (in != null && Font.loadFont(in, 13) != null) {
					count++;
				}
			} catch (Exception e) {
				LOGGER.log(Level.WARNING, "Không nạp được font " + file, e);
			}
		}
		loaded = count > 0;
		if (!loaded) {
			LOGGER.warning("Không nạp được font Inter, dùng font hệ thống");
		}
		return loaded;
	}
}
