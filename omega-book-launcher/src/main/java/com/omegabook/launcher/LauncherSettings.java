package com.omegabook.launcher;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URI;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.PublicKey;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;

import com.omegabook.common.release.ReleaseSignatures;

/**
 * Thư mục dữ liệu, địa chỉ máy chủ, khoá công khai của trình cập nhật.
 * <p>
 * Thư mục dữ liệu ({@code -Domega.launcher.dataDir} để thay): macOS {@code ~/Library/Application Support/OmegaBook},
 * Windows {@code %LOCALAPPDATA%\OmegaBook}, Linux {@code $XDG_DATA_HOME/omegabook} hoặc
 * {@code ~/.local/share/omegabook}.
 * <p>
 * Địa chỉ máy chủ (cao xuống thấp): {@code -Domega.server.url}, biến môi trường {@code OMEGA_SERVER_URL}, file
 * {@code omega-book-client.properties} ở thư mục làm việc, ở thư mục dữ liệu (lần chạy đầu ghi vào đây), ở thư mục cài
 * đặt (bộ cài có thể kèm sẵn).
 * <p>
 * Khoá công khai: lần chạy đầu chép {@code release-public-key.txt} đi kèm bộ cài vào thư mục dữ liệu ("ghim"); từ đó
 * luôn dùng khoá đã ghim, kể cả khi file đi kèm bộ cài đổi. {@code -Domega.launcher.publicKeyFile} chỉ để thử.
 */
public final class LauncherSettings {

	public static final String CONFIG_FILE = "omega-book-client.properties";
	public static final String KEY_FILE = "release-public-key.txt";
	public static final String SERVER_URL = "omega.server.url";
	public static final String JVM_OPTIONS = "client.jvm-options";

	private final Path dataDir;
	private final Path appDir;
	private final Map<String, String> env;
	private final Properties system;

	public LauncherSettings(Path dataDir, Path appDir, Map<String, String> env, Properties system) {
		this.dataDir = dataDir.toAbsolutePath().normalize();
		this.appDir = appDir == null ? null : appDir.toAbsolutePath().normalize();
		this.env = env;
		this.system = system;
	}

	/** Theo máy đang chạy. */
	public static LauncherSettings detect() {
		Properties system = System.getProperties();
		Map<String, String> env = System.getenv();
		return new LauncherSettings(defaultDataDir(system, env), installDir(), env, system);
	}

	static Path defaultDataDir(Properties system, Map<String, String> env) {
		String override = system.getProperty("omega.launcher.dataDir");
		if (override != null && !override.isBlank()) {
			return Path.of(override.strip());
		}
		String os = system.getProperty("os.name", "").toLowerCase(Locale.ROOT);
		Path home = Path.of(system.getProperty("user.home", "."));
		if (os.contains("win")) {
			String local = env.get("LOCALAPPDATA");
			return (local == null || local.isBlank() ? home.resolve("AppData").resolve("Local") : Path.of(local))
					.resolve("OmegaBook");
		}
		if (os.contains("mac") || os.contains("darwin")) {
			return home.resolve("Library").resolve("Application Support").resolve("OmegaBook");
		}
		String xdg = env.get("XDG_DATA_HOME");
		return (xdg == null || xdg.isBlank() ? home.resolve(".local").resolve("share") : Path.of(xdg))
				.resolve("omegabook");
	}

	/** Thư mục chứa jar của trình cập nhật (trong bản cài jpackage: thư mục app). */
	static Path installDir() {
		try {
			Path jar = Path.of(LauncherSettings.class.getProtectionDomain().getCodeSource().getLocation().toURI());
			return Files.isRegularFile(jar) ? jar.getParent() : null;
		} catch (URISyntaxException | RuntimeException e) {
			return null;
		}
	}

	public Path dataDir() {
		return dataDir;
	}

	public Path appDir() {
		return appDir;
	}

	public Path logsDir() {
		return dataDir.resolve("logs");
	}

	// ---------------------------------------------------------------- máy chủ

	/** Địa chỉ máy chủ, {@code null} nếu chưa có ở đâu cả (lần chạy đầu: hỏi người dùng). */
	public URI serverUrl() {
		String value = system.getProperty(SERVER_URL);
		if (isBlank(value)) {
			value = env.get("OMEGA_SERVER_URL");
		}
		for (Path file : configFiles()) {
			if (!isBlank(value)) {
				break;
			}
			value = read(file).getProperty(SERVER_URL);
		}
		return isBlank(value) ? null : parseUrl(value);
	}

	private List<Path> configFiles() {
		List<Path> files = new ArrayList<>();
		files.add(Path.of(CONFIG_FILE));
		files.add(dataDir.resolve(CONFIG_FILE));
		if (appDir != null) {
			files.add(appDir.resolve(CONFIG_FILE));
		}
		return files;
	}

	/**
	 * Địa chỉ người dùng gõ: thêm {@code http://} nếu thiếu, bỏ {@code /} cuối.
	 *
	 * @throws IllegalArgumentException nếu không phải địa chỉ http(s) hợp lệ
	 */
	public static URI parseUrl(String text) {
		String value = text.strip();
		if (!value.contains("://")) {
			value = "http://" + value;
		}
		while (value.endsWith("/")) {
			value = value.substring(0, value.length() - 1);
		}
		URI uri;
		try {
			uri = new URI(value);
		} catch (URISyntaxException e) {
			throw new IllegalArgumentException("Địa chỉ máy chủ không hợp lệ: " + text);
		}
		if (uri.getHost() == null || !("http".equals(uri.getScheme()) || "https".equals(uri.getScheme()))
				|| uri.getQuery() != null || uri.getFragment() != null) {
			throw new IllegalArgumentException("Địa chỉ máy chủ phải có dạng http://máy-chủ:8080");
		}
		return uri;
	}

	/** Ghi địa chỉ máy chủ vào thư mục dữ liệu (giữ các khoá khác của file). */
	public void saveServerUrl(URI url) throws IOException {
		Path file = dataDir.resolve(CONFIG_FILE);
		Properties properties = read(file);
		properties.setProperty(SERVER_URL, url.toString());
		Files.createDirectories(dataDir);
		Path temp = file.resolveSibling(CONFIG_FILE + ".tmp");
		try (OutputStream out = Files.newOutputStream(temp)) {
			properties.store(new java.io.OutputStreamWriter(out, StandardCharsets.UTF_8),
					"Omega Book: địa chỉ máy chủ (trình cập nhật ghi ở lần chạy đầu)");
		}
		Installation.replace(temp, file);
	}

	/** Tuỳ chọn JVM thêm cho client ({@code client.jvm-options} trong file cấu hình ở thư mục dữ liệu). */
	public List<String> clientJvmOptions() {
		String value = read(dataDir.resolve(CONFIG_FILE)).getProperty(JVM_OPTIONS, "");
		List<String> options = new ArrayList<>();
		for (String option : value.strip().split("\\s+")) {
			if (option.startsWith("-X") || option.startsWith("-D")) {
				options.add(option);
			}
		}
		return options;
	}

	// ---------------------------------------------------------------- khoá công khai

	/**
	 * Khoá công khai đã ghim. Chưa ghim thì ghim khoá đi kèm bộ cài. Không có khoá nào: {@code null} (khi đó không cài
	 * và không chạy bản nào, vì không kiểm tra được chữ ký).
	 *
	 * @throws IllegalStateException nếu file khoá hỏng
	 */
	public PublicKey publicKey(java.util.function.Consumer<String> log) throws IOException {
		String override = system.getProperty("omega.launcher.publicKeyFile");
		if (!isBlank(override)) {
			return readKey(Path.of(override.strip()));
		}
		Path pinned = dataDir.resolve(KEY_FILE);
		Path shipped = appDir == null ? null : appDir.resolve(KEY_FILE);
		if (Files.isRegularFile(pinned)) {
			PublicKey key = readKey(pinned);
			if (shipped != null && Files.isRegularFile(shipped)) {
				try {
					PublicKey other = readKey(shipped);
					if (!other.equals(key)) {
						log.accept("Khoá đi kèm bộ cài (" + ReleaseSignatures.fingerprint(other)
								+ ") khác khoá đã ghim (" + ReleaseSignatures.fingerprint(key)
								+ "): vẫn dùng khoá đã ghim. Đổi khoá: xoá " + pinned + " rồi mở lại.");
					}
				} catch (RuntimeException e) {
					log.accept("Khoá đi kèm bộ cài hỏng: " + e.getMessage());
				}
			}
			return key;
		}
		if (shipped == null || !Files.isRegularFile(shipped)) {
			return null;
		}
		PublicKey key = readKey(shipped);
		Files.createDirectories(dataDir);
		Path temp = pinned.resolveSibling(KEY_FILE + ".tmp");
		Files.writeString(temp, ReleaseSignatures.publicKeyText(key), StandardCharsets.UTF_8);
		Installation.replace(temp, pinned);
		log.accept("Đã ghim khoá công khai " + ReleaseSignatures.fingerprint(key) + " vào " + pinned);
		return key;
	}

	private static PublicKey readKey(Path file) throws IOException {
		try {
			return ReleaseSignatures.readPublicKey(Files.readString(file, StandardCharsets.UTF_8));
		} catch (IllegalArgumentException e) {
			throw new IllegalStateException("File khoá công khai " + file + " hỏng: " + e.getMessage(), e);
		}
	}

	// ---------------------------------------------------------------- tiện ích

	static Properties read(Path file) {
		Properties properties = new Properties();
		if (Files.isRegularFile(file)) {
			try (InputStream in = Files.newInputStream(file)) {
				properties.load(new java.io.InputStreamReader(in, StandardCharsets.UTF_8));
			} catch (IOException | IllegalArgumentException e) {
				// File hỏng: coi như trống
			}
		}
		return properties;
	}

	private static boolean isBlank(String value) {
		return value == null || value.isBlank();
	}

	Properties system() {
		return system;
	}
}
