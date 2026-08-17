package com.omegabook.fx.theme;

import java.io.IOException;
import java.io.InputStream;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Properties;
import java.util.logging.Level;
import java.util.logging.Logger;

import javafx.scene.paint.Color;

/**
 * Đọc màu mặc định (trong jar) và màu của người dùng (file {@code theme.properties} trong thư mục người dùng), ghi
 * màu người dùng chọn trên trang "Giao diện".
 * <p>
 * File của người dùng: system property {@code omega.theme.file} nếu có, không thì
 * {@code <thư mục người dùng>/.omegabook/theme.properties} (Windows: {@code %USERPROFILE%\.omegabook\theme.properties}).
 */
public final class ThemeFile {

	private static final Logger LOGGER = Logger.getLogger(ThemeFile.class.getName());
	public static final String DEFAULTS = "theme-default.properties";
	public static final String PATH_PROPERTY = "omega.theme.file";

	private ThemeFile() {
	}

	/** Đường dẫn file màu của người dùng (có thể chưa tồn tại). */
	public static Path userFile() {
		String custom = System.getProperty(PATH_PROPERTY);
		if (custom != null && !custom.isBlank()) {
			return Path.of(custom.trim());
		}
		return Path.of(System.getProperty("user.home"), ".omegabook", "theme.properties");
	}

	/** Màu mặc định trong jar. */
	public static Map<String, String> defaults() {
		try (InputStream in = ThemeFile.class.getResourceAsStream(DEFAULTS)) {
			if (in == null) {
				LOGGER.severe("Không tìm thấy " + DEFAULTS + " trong jar");
				return Map.of();
			}
			return read(new java.io.InputStreamReader(in, StandardCharsets.UTF_8));
		} catch (IOException e) {
			LOGGER.log(Level.SEVERE, "Không đọc được " + DEFAULTS, e);
			return Map.of();
		}
	}

	/** Màu của người dùng; rỗng nếu chưa có file hoặc không đọc được (ghi cảnh báo, không làm hỏng ứng dụng). */
	public static Map<String, String> user(Path file) {
		if (!Files.isRegularFile(file)) {
			return Map.of();
		}
		try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
			return read(reader);
		} catch (IOException | IllegalArgumentException e) {
			LOGGER.log(Level.WARNING, "Không đọc được file màu " + file + ", dùng màu mặc định", e);
			return Map.of();
		}
	}

	private static Map<String, String> read(Reader reader) throws IOException {
		Properties properties = new Properties();
		properties.load(reader);
		Map<String, String> result = new LinkedHashMap<>();
		for (String key : properties.stringPropertyNames()) {
			result.put(key, properties.getProperty(key));
		}
		return result;
	}

	/** Bảng màu: mặc định + file người dùng; màu sai bị bỏ qua và ghi cảnh báo. */
	public static ThemeColors load(Path userFile) {
		return ThemeColors.of(defaults(), user(userFile), warning -> LOGGER.warning(warning + " (" + userFile + ")"));
	}

	/** Ghi các màu người dùng chọn (ghi đè cả file). Không có màu nào thì xoá file. */
	public static void save(Path file, Map<String, Color> overrides) throws IOException {
		if (overrides.isEmpty()) {
			Files.deleteIfExists(file);
			return;
		}
		Path absolute = file.toAbsolutePath();
		Files.createDirectories(absolute.getParent());
		Path temp = Files.createTempFile(absolute.getParent(), ".theme-", ".properties");
		try {
			try (Writer out = Files.newBufferedWriter(temp, StandardCharsets.UTF_8)) {
				out.write("# Màu giao diện của Omega Book (client JavaFX), ghi bởi trang \"Giao diện\" lúc "
						+ LocalDateTime.now().format(DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm")) + ".\n");
				out.write("# Sửa tay được: <light|dark>.<tên màu>=#RRGGBB. Danh sách tên màu và ý nghĩa: README,\n");
				out.write("# mục \"Đổi màu giao diện\". Xoá một dòng để về màu mặc định, xoá file để về mặc định hết.\n");
				for (Map.Entry<String, Color> entry : overrides.entrySet()) {
					out.write(entry.getKey() + "=" + Colors.hex(entry.getValue()) + "\n");
				}
			}
			Files.move(temp, absolute, StandardCopyOption.REPLACE_EXISTING);
		} finally {
			Files.deleteIfExists(temp);
		}
	}
}
