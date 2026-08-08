package com.omegabook.server.dbtool;

import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;

import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.configuration.FluentConfiguration;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.ConfigurationPropertyName;
import org.springframework.boot.context.properties.source.ConfigurationPropertySource;
import org.springframework.boot.context.properties.source.ConfigurationPropertySources;
import org.springframework.boot.context.properties.source.IterableConfigurationPropertySource;
import org.springframework.boot.flyway.autoconfigure.FlywayProperties;
import org.springframework.core.env.ConfigurableEnvironment;

/**
 * Cấu hình Flyway của lệnh dữ liệu, lấy từ CHÍNH cấu hình của server: nhóm {@code spring.flyway.*} trong
 * application.yml (cùng biến môi trường, file cấu hình ngoài, profile), gắn vào {@link FlywayProperties} của Spring
 * Boot bằng cùng cơ chế binding. Vì vậy server và lệnh dữ liệu dùng cùng thư mục migration, placeholder
 * ({@code storageDir} cho migration V10), bảng lịch sử... và không thể lệch nhau: application.yml là nơi duy nhất.
 * <p>
 * Lệnh chỉ áp dụng các khoá trong {@link #SUPPORTED}, đúng cách Spring Boot áp dụng chúng. Gặp khoá
 * {@code spring.flyway.*} khác, lệnh dừng và báo tên khoá (thay vì âm thầm chạy khác server): khi thêm khoá mới vào
 * application.yml thì bổ sung vào đây. Test {@code FlywaySettingsIntegrationTest} so cấu hình Flyway của server đang
 * chạy với cấu hình lệnh tạo ra.
 * <p>
 * Lưu ý: migration Java (như V10) phải được Flyway tự tìm trong {@code classpath:db/migration}, không được là bean
 * Spring, vì lệnh dữ liệu không khởi động Spring.
 */
public final class FlywaySettings {

	/** Khoá {@code spring.flyway.*} (sau tiền tố) lệnh dữ liệu áp dụng giống Spring Boot. */
	static final Set<String> SUPPORTED = Set.of("enabled", "locations", "fail-on-missing-locations",
			"validate-on-migrate", "validate-migration-naming", "placeholders", "placeholder-replacement",
			"placeholder-prefix", "placeholder-suffix", "placeholder-separator", "table", "schemas", "default-schema",
			"create-schemas", "encoding", "out-of-order", "connect-retries", "connect-retries-interval", "clean-disabled",
			"sql-migration-prefix", "sql-migration-separator", "sql-migration-suffixes");

	private static final ConfigurationPropertyName PREFIX = ConfigurationPropertyName.of("spring.flyway");

	private final FlywayProperties properties;

	FlywaySettings(FlywayProperties properties) {
		this.properties = properties;
	}

	/**
	 * Đọc {@code spring.flyway.*} từ môi trường đã nạp cấu hình kiểu Spring Boot.
	 *
	 * @throws DbToolException khi cấu hình có khoá lệnh chưa hỗ trợ
	 */
	static FlywaySettings bind(ConfigurableEnvironment environment) {
		Set<String> supported = SUPPORTED.stream().map(k -> k.replace("-", "")).collect(Collectors.toSet());
		Set<String> unsupported = new TreeSet<>();
		for (ConfigurationPropertySource source : ConfigurationPropertySources.get(environment)) {
			if (source instanceof IterableConfigurationPropertySource iterable) {
				iterable.stream().filter(PREFIX::isAncestorOf).forEach(name -> {
					String key = name.getElement(PREFIX.getNumberOfElements(), ConfigurationPropertyName.Form.UNIFORM);
					if (!supported.contains(key)) {
						unsupported.add(name.toString());
					}
				});
			}
		}
		if (!unsupported.isEmpty()) {
			throw new DbToolException("Cấu hình server có khoá Flyway mà lệnh dữ liệu chưa áp dụng được: " + unsupported
					+ ". Lệnh dừng để không chạy migration khác server; bổ sung khoá vào FlywaySettings.SUPPORTED và "
					+ "FlywaySettings.configure().");
		}
		FlywayProperties properties = Binder.get(environment).bind("spring.flyway", FlywayProperties.class)
				.orElseGet(FlywayProperties::new);
		return new FlywaySettings(properties);
	}

	/** Cấu hình Flyway trỏ tới CSDL đích, y như server (target như server: bản mới nhất). */
	public FluentConfiguration configure(String url, String user, String password) {
		FlywayProperties p = properties;
		FluentConfiguration c = Flyway.configure(Thread.currentThread().getContextClassLoader())
				.dataSource(url, user, password);
		// Spring Boot thay {vendor} theo loại CSDL; đích luôn là PostgreSQL.
		c.locations(p.getLocations().stream().map(l -> l.replace("{vendor}", "postgresql")).toArray(String[]::new));
		c.failOnMissingLocations(p.isFailOnMissingLocations());
		c.validateOnMigrate(p.isValidateOnMigrate());
		c.validateMigrationNaming(p.isValidateMigrationNaming());
		c.placeholders(p.getPlaceholders());
		c.placeholderReplacement(p.isPlaceholderReplacement());
		c.placeholderPrefix(p.getPlaceholderPrefix());
		c.placeholderSuffix(p.getPlaceholderSuffix());
		c.placeholderSeparator(p.getPlaceholderSeparator());
		c.table(p.getTable());
		c.schemas(p.getSchemas().toArray(String[]::new));
		if (p.getDefaultSchema() != null) {
			c.defaultSchema(p.getDefaultSchema());
		}
		c.createSchemas(p.isCreateSchemas());
		c.encoding(p.getEncoding());
		c.outOfOrder(p.isOutOfOrder());
		c.connectRetries(p.getConnectRetries());
		Duration interval = p.getConnectRetriesInterval();
		if (interval != null) {
			c.connectRetriesInterval((int) interval.getSeconds());
		}
		c.cleanDisabled(p.isCleanDisabled());
		c.sqlMigrationPrefix(p.getSqlMigrationPrefix());
		c.sqlMigrationSeparator(p.getSqlMigrationSeparator());
		c.sqlMigrationSuffixes(p.getSqlMigrationSuffixes().toArray(String[]::new));
		// Hai thiết lập Spring Boot luôn áp dụng (giá trị mặc định của FlywayProperties), không có khoá trong yml.
		c.loggers(p.getLoggers());
		if (p.getTarget() != null) {
			c.target(p.getTarget()); // "latest"; lệnh đặt lại target khi chỉ migrate tới VN
		}
		return c;
	}

	/** Tên bảng lịch sử Flyway (cũng là tên bảng lịch sử ở CSDL SQL Server cũ, server cũ dùng cùng cấu hình). */
	public String table() {
		return properties.getTable();
	}

	public Map<String, String> placeholders() {
		return Map.copyOf(properties.getPlaceholders());
	}

	public List<String> locations() {
		return List.copyOf(properties.getLocations());
	}

	/** Bảng lịch sử Flyway viết thường (PostgreSQL gấp tên không đặt trong ngoặc kép về chữ thường). */
	String tableLowerCase() {
		return table().toLowerCase(Locale.ROOT);
	}
}
