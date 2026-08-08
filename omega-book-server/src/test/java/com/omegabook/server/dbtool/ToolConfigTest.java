package com.omegabook.server.dbtool;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.file.Path;
import java.util.Map;

import org.junit.jupiter.api.Test;

/** Lệnh dữ liệu đọc application.yml và biến môi trường giống server, không khởi động Spring. */
class ToolConfigTest {

	private static final DbToolArgs TRANSFER = DbToolArgs.parse(new String[] { "db-transfer",
			"--source-url=jdbc:sqlserver://cu:1433;databaseName=OmegaBook2", "--source-user=sa" });

	@Test
	void targetAndStorageComeFromTheServerVariables() {
		ToolConfig config = ToolConfig.load(Map.of("OMEGA_DB_URL", "jdbc:postgresql://db.example:5432/shop",
				"OMEGA_DB_USERNAME", "shop", "OMEGA_DB_PASSWORD", "bi-mat", "OMEGA_STORAGE_DIR", "/srv/omega-data",
				"OMEGA_SOURCE_DB_PASSWORD", "mat-khau-cu"));

		ToolConfig.Connect target = config.target(TRANSFER);
		assertThat(target.url()).isEqualTo("jdbc:postgresql://db.example:5432/shop");
		assertThat(target.user()).isEqualTo("shop");
		assertThat(target.password()).isEqualTo("bi-mat");
		assertThat(target.toString()).doesNotContain("bi-mat");

		ToolConfig.Connect source = config.source(TRANSFER);
		assertThat(source.url()).isEqualTo("jdbc:sqlserver://cu:1433;databaseName=OmegaBook2");
		assertThat(source.user()).isEqualTo("sa");
		assertThat(source.password()).isEqualTo("mat-khau-cu");

		// Placeholder storageDir của Flyway = omega.storage.dir, như server (spring.flyway.placeholders).
		assertThat(config.flyway().placeholders()).containsEntry("storageDir", "/srv/omega-data");
		assertThat(config.storageDir()).isEqualTo(Path.of("/srv/omega-data"));
		assertThat(config.flyway().locations()).containsExactly("classpath:db/migration");
		assertThat(config.flyway().table()).isEqualTo("flyway_schema_history");
	}

	@Test
	void defaultsAreTheServerDefaults() {
		ToolConfig config = ToolConfig.load(Map.of());
		ToolConfig.Connect target = config.target(TRANSFER);
		assertThat(target.url()).isEqualTo("jdbc:postgresql://localhost:5432/omegabook");
		assertThat(target.user()).isEqualTo("omega");
		assertThat(target.password()).isEmpty();
		assertThat(config.flyway().placeholders()).containsEntry("storageDir", "./omega-data");
		assertThat(config.storageDir()).isEqualTo(Path.of("omega-data").toAbsolutePath());
	}

	@Test
	void commandLineOverridesTargetUrlAndUser() {
		DbToolArgs args = DbToolArgs.parse(new String[] { "db-load-sample", "mau.sql",
				"--target-url=jdbc:postgresql://localhost:5433/dev", "--target-user=dev" });
		ToolConfig.Connect target = ToolConfig.load(Map.of("OMEGA_DB_URL", "jdbc:postgresql://khac/khac",
				"OMEGA_DB_PASSWORD", "pw")).target(args);
		assertThat(target.url()).isEqualTo("jdbc:postgresql://localhost:5433/dev");
		assertThat(target.user()).isEqualTo("dev");
		assertThat(target.password()).isEqualTo("pw");
	}

	@Test
	void flywaySettingsTheCommandCannotApplyStopIt() {
		// Server sẽ áp dụng khoá này còn lệnh thì không: dừng thay vì chạy migration khác server.
		assertThatThrownBy(() -> ToolConfig.load(Map.of("SPRING_FLYWAY_BASELINEONMIGRATE", "true")))
				.isInstanceOf(DbToolException.class).hasMessageContaining("spring.flyway.baselineonmigrate");
		// Khoá được hỗ trợ thì áp dụng như server.
		ToolConfig config = ToolConfig.load(Map.of("SPRING_FLYWAY_TABLE", "lich_su", "SPRING_FLYWAY_PLACEHOLDERS_VUNG",
				"mien-nam", "SPRING_FLYWAY_OUTOFORDER", "true"));
		assertThat(config.flyway().table()).isEqualTo("lich_su");
		assertThat(config.flyway().placeholders()).containsEntry("vung", "mien-nam");
		assertThat(config.flyway().configure("jdbc:postgresql://h/db", "u", "p").isOutOfOrder()).isTrue();
	}

	@Test
	void missingSourcePasswordIsReported() {
		ToolConfig config = ToolConfig.load(Map.of());
		assertThatThrownBy(() -> config.source(TRANSFER)).isInstanceOf(DbToolException.class)
				.hasMessageContaining("OMEGA_SOURCE_DB_PASSWORD");
	}

	@Test
	void targetMustBePostgresql() {
		ToolConfig config = ToolConfig.load(Map.of("OMEGA_DB_URL", "jdbc:sqlserver://localhost;password=x"));
		assertThatThrownBy(() -> config.target(TRANSFER)).isInstanceOf(DbToolException.class)
				.hasMessageContaining("PostgreSQL").hasMessageContaining("password=***").hasMessageNotContaining("=x");
	}
}
