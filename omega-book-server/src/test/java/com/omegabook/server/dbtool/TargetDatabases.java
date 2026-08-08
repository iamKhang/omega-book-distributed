package com.omegabook.server.dbtool;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Stream;

import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.MigrationInfo;
import org.flywaydb.core.api.MigrationInfoService;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

/**
 * CSDL PostgreSQL đích cho test của lệnh dữ liệu: mỗi test một CSDL trống, chủ sở hữu là tài khoản thường
 * {@value #OWNER} (không phải superuser), tạo đúng như README hướng dẫn cho CSDL thật.
 */
final class TargetDatabases {

	static final String OWNER = "omega";
	static final String OWNER_PASSWORD = "omega-test";

	private static final AtomicInteger COUNTER = new AtomicInteger();

	private final PostgreSQLContainer container;
	private boolean ownerCreated;

	TargetDatabases(PostgreSQLContainer container) {
		this.container = container;
	}

	/** Cùng ảnh, cùng collation với CSDL thật (README) và integration test của server. */
	static PostgreSQLContainer container() {
		return new PostgreSQLContainer(DockerImageName.parse("postgres:18")).withEnv("POSTGRES_INITDB_ARGS",
				"--encoding=UTF8 --locale-provider=icu --icu-locale=vi-VN");
	}

	/** Tạo một CSDL trống mới, trả về JDBC URL. */
	synchronized String create(String prefix) throws SQLException {
		String name = prefix + "_" + COUNTER.incrementAndGet();
		try (Connection admin = DriverManager.getConnection(container.getJdbcUrl(), container.getUsername(),
				container.getPassword()); Statement st = admin.createStatement()) {
			if (!ownerCreated) {
				st.execute("CREATE ROLE " + OWNER + " LOGIN PASSWORD '" + OWNER_PASSWORD + "'");
				ownerCreated = true;
			}
			st.execute("CREATE DATABASE " + name + " OWNER " + OWNER
					+ " ENCODING 'UTF8' LOCALE_PROVIDER icu ICU_LOCALE 'vi-VN' TEMPLATE template0");
		}
		return "jdbc:postgresql://" + container.getHost() + ":" + container.getMappedPort(5432) + "/" + name;
	}

	static Connection connect(String url) throws SQLException {
		return DriverManager.getConnection(url, OWNER, OWNER_PASSWORD);
	}

	/** Biến môi trường như khi chạy thật: đích = OMEGA_DB_*, thư mục lưu trữ riêng cho từng test. */
	static Map<String, String> env(String targetUrl, Path storage, String sourcePassword) {
		Map<String, String> env = new HashMap<>();
		env.put("OMEGA_DB_URL", targetUrl);
		env.put("OMEGA_DB_USERNAME", OWNER);
		env.put("OMEGA_DB_PASSWORD", OWNER_PASSWORD);
		env.put("OMEGA_STORAGE_DIR", storage.toString());
		if (sourcePassword != null) {
			env.put("OMEGA_SOURCE_DB_PASSWORD", sourcePassword);
		}
		return env;
	}

	record Result(int code, String out, String err) {

		@Override
		public String toString() {
			return "mã thoát " + code + "\n--- out ---\n" + out + "\n--- err ---\n" + err;
		}
	}

	static Result run(Map<String, String> env, String... args) {
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		ByteArrayOutputStream err = new ByteArrayOutputStream();
		int code = DbTool.run(args, env, new PrintStream(out, true, StandardCharsets.UTF_8),
				new PrintStream(err, true, StandardCharsets.UTF_8));
		return new Result(code, out.toString(StandardCharsets.UTF_8), err.toString(StandardCharsets.UTF_8));
	}

	/** Thông tin migration của đích theo đúng cấu hình của server (application.yml). */
	static MigrationInfoService migrationInfo(String url, Path storage) {
		Flyway flyway = ToolConfig.load(env(url, storage, null)).flyway().configure(url, OWNER, OWNER_PASSWORD).load();
		return flyway.info();
	}

	/** Phiên bản cao nhất trong classpath:db/migration (V9 hôm nay, V10 khi có migration ảnh...). */
	static String latestVersion(MigrationInfoService info) {
		return Arrays.stream(info.all()).map(MigrationInfo::getVersion).filter(v -> v != null).max(Comparable::compareTo)
				.orElseThrow().getVersion();
	}

	static long count(Connection c, String table) throws SQLException {
		try (Statement st = c.createStatement(); ResultSet rs = st.executeQuery("select count(*) from " + table)) {
			rs.next();
			return rs.getLong(1);
		}
	}

	static List<Map<String, Object>> rows(Connection c, String sql, Object... args) throws SQLException {
		try (PreparedStatement ps = c.prepareStatement(sql)) {
			for (int i = 0; i < args.length; i++) {
				ps.setObject(i + 1, args[i]);
			}
			try (ResultSet rs = ps.executeQuery()) {
				List<Map<String, Object>> result = new ArrayList<>();
				int n = rs.getMetaData().getColumnCount();
				while (rs.next()) {
					Map<String, Object> row = new HashMap<>();
					for (int i = 1; i <= n; i++) {
						row.put(rs.getMetaData().getColumnLabel(i).toLowerCase(), rs.getObject(i));
					}
					result.add(row);
				}
				return result;
			}
		}
	}

	static Map<String, Object> row(Connection c, String sql, Object... args) throws SQLException {
		List<Map<String, Object>> rows = rows(c, sql, args);
		if (rows.size() != 1) {
			throw new AssertionError(sql + ": " + rows.size() + " dòng");
		}
		return rows.get(0);
	}

	static boolean hasColumn(Connection c, String table, String column) throws SQLException {
		return !rows(c, "select 1 from information_schema.columns where table_schema = current_schema() "
				+ "and table_name = ? and column_name = ?", table, column).isEmpty();
	}

	/**
	 * Ảnh sản phẩm còn nguyên byte: trong cột Product.image (tới V9) hoặc, khi migration ảnh đã chuyển ảnh ra đĩa, là một
	 * file trong thư mục lưu trữ của lần chạy này.
	 */
	static boolean imageKept(Connection c, Path storage, String productId, byte[] expected) throws SQLException {
		if (hasColumn(c, "product", "image")) {
			Object image = row(c, "select image from product where productid = ?", productId).get("image");
			return image instanceof byte[] bytes && Arrays.equals(bytes, expected);
		}
		if (!Files.isDirectory(storage)) {
			return false;
		}
		try (Stream<Path> files = Files.walk(storage)) {
			return files.filter(Files::isRegularFile).anyMatch(p -> {
				try {
					return Arrays.equals(Files.readAllBytes(p), expected);
				} catch (IOException e) {
					throw new UncheckedIOException(e);
				}
			});
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}
}
