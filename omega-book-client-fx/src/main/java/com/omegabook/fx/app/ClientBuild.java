package com.omegabook.fx.app;

import java.io.IOException;
import java.io.InputStream;
import java.util.Properties;
import java.util.logging.Level;
import java.util.logging.Logger;

import com.omegabook.client.api.ClientIdentity;
import com.omegabook.common.release.ClientVersion;
import com.omegabook.common.release.ReleasePlatform;
import com.omegabook.common.release.ReleaseProtocol;

/**
 * Phiên bản, nền tảng của bản build đang chạy (resource {@code com/omegabook/fx/build.properties} do Maven điền) và
 * việc có chạy qua trình cập nhật ({@code omega-book-launcher}) hay không.
 * <p>
 * Bản build thường có phiên bản {@code dev}; bản phát hành có số thật ({@code -Domega.release.version=2.1.0}). Thuộc
 * tính hệ thống {@code omega.client.version} thay phiên bản (chỉ để thử).
 */
public final class ClientBuild {

	private static final Logger LOGGER = Logger.getLogger(ClientBuild.class.getName());
	private static final String RESOURCE = "/com/omegabook/fx/build.properties";
	private static final Properties BUILD = load();

	private ClientBuild() {
	}

	private static Properties load() {
		Properties properties = new Properties();
		try (InputStream in = ClientBuild.class.getResourceAsStream(RESOURCE)) {
			if (in != null) {
				properties.load(in);
			}
		} catch (IOException e) {
			LOGGER.log(Level.WARNING, "Không đọc được " + RESOURCE, e);
		}
		return properties;
	}

	/** Chữ phiên bản như lúc build ({@code dev} nếu không rõ). */
	public static String version() {
		String override = System.getProperty("omega.client.version");
		if (override != null && ClientVersion.tryParse(override.strip()) != null) {
			return override.strip();
		}
		String value = BUILD.getProperty("version", "").strip();
		// Chưa qua Maven (chạy trong IDE từ thư mục nguồn): còn nguyên ${...}.
		return ClientVersion.tryParse(value) == null ? ClientVersion.DEV_TEXT : value;
	}

	public static ClientVersion parsedVersion() {
		return ClientVersion.parse(version());
	}

	public static boolean isDev() {
		return parsedVersion().isDev();
	}

	/** Nền tảng ghi lúc build, không có thì đoán theo máy đang chạy ({@code null} nếu không nhận ra). */
	public static ReleasePlatform platform() {
		String value = BUILD.getProperty("platform", "").strip();
		return ReleasePlatform.fromId(value).orElseGet(ReleasePlatform::current);
	}

	/** Phiên bản trình cập nhật đã mở ứng dụng, {@code null} nếu chạy thẳng ({@code java -jar}). */
	public static String launcherVersion() {
		String value = System.getProperty(ReleaseProtocol.PROPERTY_LAUNCHER_VERSION);
		return value == null || value.isBlank() ? null : value.strip();
	}

	/** Có trình cập nhật đứng sau: thoát với mã {@link ReleaseProtocol#UPDATE_EXIT_CODE} là được cập nhật. */
	public static boolean underLauncher() {
		return launcherVersion() != null;
	}

	/** Danh tính gửi kèm mọi yêu cầu tới máy chủ. */
	public static ClientIdentity identity() {
		ReleasePlatform platform = platform();
		return new ClientIdentity(ReleaseProtocol.APP_FX, version(), platform == null ? null : platform.id());
	}
}
