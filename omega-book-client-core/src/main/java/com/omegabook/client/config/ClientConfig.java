package com.omegabook.client.config;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Cấu hình kết nối của client.
 * <p>
 * Thứ tự ưu tiên (cao xuống thấp): system property {@code -Domega.server.url=...},
 * biến môi trường {@code OMEGA_SERVER_URL}, file {@code omega-book-client.properties}
 * trong thư mục làm việc, giá trị mặc định.
 *
 * @param serverUrl địa chỉ REST server (Spring Boot)
 */
public record ClientConfig(URI serverUrl) {

	public static final String FILE_NAME = "omega-book-client.properties";
	private static final Logger LOGGER = Logger.getLogger(ClientConfig.class.getName());

	public static ClientConfig load() {
		Properties file = new Properties();
		Path path = Path.of(FILE_NAME);
		if (Files.isRegularFile(path)) {
			try (InputStream in = Files.newInputStream(path)) {
				file.load(in);
			} catch (IOException e) {
				LOGGER.log(Level.WARNING, "Không đọc được " + path.toAbsolutePath(), e);
			}
		}
		String serverUrl = value(file, "omega.server.url", "OMEGA_SERVER_URL", "http://localhost:8080");
		return new ClientConfig(URI.create(stripTrailingSlash(serverUrl)));
	}

	private static String value(Properties file, String key, String env, String defaultValue) {
		String value = System.getProperty(key);
		if (isBlank(value)) {
			value = System.getenv(env);
		}
		if (isBlank(value)) {
			value = file.getProperty(key);
		}
		return isBlank(value) ? defaultValue : value.trim();
	}

	private static boolean isBlank(String value) {
		return value == null || value.isBlank();
	}

	private static String stripTrailingSlash(String url) {
		String result = url.trim();
		while (result.endsWith("/")) {
			result = result.substring(0, result.length() - 1);
		}
		return result;
	}
}
