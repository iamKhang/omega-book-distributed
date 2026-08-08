package com.omegabook.server.dbtool;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * Migration V1 (unaccent, omega_fold) và V9 (pg_trgm) không phụ thuộc search_path: tiện ích luôn vào schema public,
 * kể cả khi CSDL có schema trùng tên tài khoản ("$user" đứng đầu search_path mặc định). Tiện ích đã có sẵn ở schema
 * khác thì migration dừng với thông báo chỉ cách sửa.
 */
@Testcontainers(disabledWithoutDocker = true)
class ExtensionSchemaIntegrationTest {

	@Container
	static final PostgreSQLContainer POSTGRES = TargetDatabases.container();

	private static TargetDatabases targets;

	@BeforeAll
	static void setUp() {
		targets = new TargetDatabases(POSTGRES);
	}

	private static Flyway flyway(String url, Path storage) {
		return ToolConfig.load(TargetDatabases.env(url, storage, null)).flyway()
				.configure(url, TargetDatabases.OWNER, TargetDatabases.OWNER_PASSWORD).load();
	}

	private static void execute(String url, String sql) throws SQLException {
		try (Connection c = TargetDatabases.connect(url); Statement st = c.createStatement()) {
			st.execute(sql);
		}
	}

	@Test
	void extensionsGoToPublicEvenWhenASchemaNamedAfterTheUserComesFirst(@TempDir Path storage) throws Exception {
		String url = targets.create("userschema");
		execute(url, "CREATE SCHEMA " + TargetDatabases.OWNER);

		flyway(url, storage).migrate();

		try (Connection c = TargetDatabases.connect(url)) {
			assertThat(TargetDatabases.rows(c,
					"select extname, extnamespace::regnamespace::text as schema from pg_extension "
							+ "where extname in ('unaccent', 'pg_trgm') order by extname"))
					.extracting(r -> r.get("extname") + "@" + r.get("schema"))
					.containsExactly("pg_trgm@public", "unaccent@public");
			assertThat(TargetDatabases.row(c, "select omega_fold('Sách Đặng') as f")).containsEntry("f", "sach dang");
		}
	}

	@Test
	void unaccentAlreadyInAnotherSchemaStopsV1WithAClearMessage(@TempDir Path storage) throws Exception {
		String url = targets.create("extschema");
		execute(url, "CREATE SCHEMA ext; CREATE EXTENSION unaccent SCHEMA ext");

		assertThatThrownBy(() -> flyway(url, storage).migrate()).hasStackTraceContaining("schema \"ext\"")
				.hasStackTraceContaining("DROP EXTENSION unaccent");

		// Cách sửa mà chủ CSDL (không phải superuser) tự làm được: xoá tiện ích, V1 tạo lại ở public.
		execute(url, "DROP EXTENSION unaccent");
		flyway(url, storage).migrate();
		try (Connection c = TargetDatabases.connect(url)) {
			assertThat(TargetDatabases.row(c, "select omega_fold('ĐẶNG') as f")).containsEntry("f", "dang");
		}
	}
}
