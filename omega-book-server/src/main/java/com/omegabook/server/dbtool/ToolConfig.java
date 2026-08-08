package com.omegabook.server.dbtool;

import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;

import org.springframework.boot.context.config.ConfigDataEnvironmentPostProcessor;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.core.env.SystemEnvironmentPropertySource;

/**
 * Cấu hình của lệnh dữ liệu, đọc giống hệt server mà KHÔNG khởi động Spring: nạp application.yml (và file cấu hình
 * ngoài, profile) bằng chính bộ nạp cấu hình của Spring Boot, biến môi trường thay cho các {@code ${...}}.
 * <ul>
 * <li>CSDL đích = {@code spring.datasource.*} của server ({@code OMEGA_DB_URL}, {@code OMEGA_DB_USERNAME},
 * {@code OMEGA_DB_PASSWORD}); {@code --target-url}, {@code --target-user} ghi đè URL, tài khoản.</li>
 * <li>Thư mục lưu trữ = {@code omega.storage.dir} ({@code OMEGA_STORAGE_DIR}, mặc định {@code ./omega-data}), đưa
 * vào Flyway qua placeholder {@code storageDir} của application.yml.</li>
 * <li>Mật khẩu SQL Server nguồn: biến môi trường {@value #SOURCE_PASSWORD_ENV}.</li>
 * </ul>
 */
final class ToolConfig {

	static final String SOURCE_PASSWORD_ENV = "OMEGA_SOURCE_DB_PASSWORD";

	private final Map<String, String> env;
	private final Binder binder;
	private final FlywaySettings flyway;

	private ToolConfig(Map<String, String> env, Binder binder, FlywaySettings flyway) {
		this.env = env;
		this.binder = binder;
		this.flyway = flyway;
	}

	/** @param env biến môi trường (truyền vào để test được; khi chạy thật là {@code System.getenv()}) */
	static ToolConfig load(Map<String, String> env) {
		ConfigurableEnvironment environment = new StandardEnvironment();
		environment.getPropertySources().replace(StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME,
				new SystemEnvironmentPropertySource(StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME,
						new HashMap<>(env)));
		ConfigDataEnvironmentPostProcessor.applyTo(environment);
		return new ToolConfig(Map.copyOf(env), Binder.get(environment), FlywaySettings.bind(environment));
	}

	FlywaySettings flyway() {
		return flyway;
	}

	/** CSDL PostgreSQL đích: URL, tài khoản như server, có thể ghi đè từ dòng lệnh; mật khẩu như server. */
	Connect target(DbToolArgs args) {
		String url = args.targetUrl() != null ? args.targetUrl() : property("spring.datasource.url");
		String user = args.targetUser() != null ? args.targetUser() : property("spring.datasource.username");
		if (url == null || !url.startsWith("jdbc:postgresql:")) {
			throw new DbToolException("CSDL đích phải là PostgreSQL (JDBC URL bắt đầu bằng jdbc:postgresql:), đang là: "
					+ Connect.mask(url) + ". Đặt OMEGA_DB_URL hoặc --target-url.");
		}
		return new Connect(url, user, property("spring.datasource.password"));
	}

	/** CSDL SQL Server nguồn: URL, tài khoản từ dòng lệnh, mật khẩu từ {@value #SOURCE_PASSWORD_ENV}. */
	Connect source(DbToolArgs args) {
		String password = env.get(SOURCE_PASSWORD_ENV);
		if (args.sourceUser() != null && (password == null || password.isEmpty())) {
			throw new DbToolException("Chưa đặt biến môi trường " + SOURCE_PASSWORD_ENV
					+ " (mật khẩu tài khoản SQL Server " + args.sourceUser() + ").");
		}
		return new Connect(args.sourceUrl(), args.sourceUser(), password);
	}

	/** {@code omega.storage.dir}: thư mục lưu file của server (ảnh sản phẩm...), dạng tuyệt đối để in ra. */
	Path storageDir() {
		String dir = property("omega.storage.dir");
		return dir == null || dir.isBlank() ? null : Path.of(dir).toAbsolutePath().normalize();
	}

	private String property(String name) {
		return binder.bind(name, String.class).orElse(null);
	}

	/** Thông tin kết nối; {@link #toString()} không in mật khẩu. */
	record Connect(String url, String user, String password) {

		/** URL để in ra màn hình: che giá trị {@code password=...} nếu có. */
		static String mask(String url) {
			return url == null ? null : url.replaceAll("(?i)(password=)[^;&]*", "$1***");
		}

		@Override
		public String toString() {
			return mask(url) + (user == null ? "" : " (tài khoản " + user + ")");
		}
	}
}
