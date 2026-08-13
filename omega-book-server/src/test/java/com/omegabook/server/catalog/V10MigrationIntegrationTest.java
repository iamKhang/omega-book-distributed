package com.omegabook.server.catalog;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Stream;

import javax.sql.DataSource;

import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.configuration.Configuration;
import org.flywaydb.core.api.configuration.FluentConfiguration;
import org.flywaydb.core.api.migration.Context;
import org.flywaydb.core.api.output.MigrateResult;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.postgresql.PostgreSQLContainer;

import com.omegabook.server.support.IntegrationTest;
import com.omegabook.server.support.TestImages;

import db.migration.V10__product_images_to_files;

/**
 * V10 chạy thật trên PostgreSQL của test, trong một schema riêng chỉ có hai bảng tối thiểu (Product có cột image,
 * Employee), để kiểm tra phần chuyển ảnh mà không phụ thuộc V1..V9. Schema bị xoá sau mỗi test.
 * <p>
 * Thêm một kịch bản nâng cấp thật: CSDL riêng (cùng container) được Flyway tạo tới V9, nạp sản phẩm có ảnh cũ
 * trong cột {@code Product.image}, rồi Flyway chạy tiếp V10 (tìm thấy Java migration sau V9__search.sql).
 */
class V10MigrationIntegrationTest extends IntegrationTest {

	private static final String SCHEMA = "v10_check";

	/** CSDL riêng cho kịch bản nâng cấp từ V9 (tạo rồi xoá trong test). */
	private static final String LEGACY_DATABASE = "omega_v10_upgrade";

	@Autowired
	private DataSource dataSource;

	@Autowired
	private PostgreSQLContainer postgres;

	@TempDir
	Path storage;

	private final byte[] jpeg = TestImages.jpeg(40, 30);
	private final byte[] png = TestImages.png(5, 6);
	private final byte[] garbage = "không phải ảnh".getBytes(StandardCharsets.UTF_8);

	@BeforeEach
	void createLegacyTables() throws Exception {
		try (Connection connection = dataSource.getConnection(); Statement statement = connection.createStatement()) {
			statement.execute("DROP SCHEMA IF EXISTS " + SCHEMA + " CASCADE");
			statement.execute("CREATE SCHEMA " + SCHEMA);
			statement.execute("CREATE TABLE " + SCHEMA + ".Employee (employeeID varchar(255) PRIMARY KEY)");
			statement.execute("CREATE TABLE " + SCHEMA
					+ ".Product (productID varchar(255) PRIMARY KEY, name text, image bytea)");
			try (PreparedStatement insert = connection
					.prepareStatement("INSERT INTO " + SCHEMA + ".Product (productID, name, image) VALUES (?, ?, ?)")) {
				for (Object[] row : new Object[][] { { "SP11020001", "Sách JPEG", jpeg }, { "SP11020002", "Sách PNG", png },
						{ "SP21010001", "Bút ảnh hỏng", garbage }, { "SP21010002", "Bút không ảnh", null } }) {
					insert.setString(1, (String) row[0]);
					insert.setString(2, (String) row[1]);
					insert.setBytes(3, (byte[]) row[2]);
					insert.executeUpdate();
				}
			}
		}
	}

	@AfterEach
	void dropSchema() throws Exception {
		try (Connection connection = dataSource.getConnection(); Statement statement = connection.createStatement()) {
			statement.execute("DROP SCHEMA IF EXISTS " + SCHEMA + " CASCADE");
		}
	}

	/** Chạy V10 như Flyway: một transaction, search_path là schema thử, placeholder storageDir. */
	private void migrate(boolean commit) throws Exception {
		Configuration configuration = Flyway.configure().placeholders(Map.of("storageDir", storage.toString()));
		try (Connection connection = dataSource.getConnection()) {
			connection.setAutoCommit(false);
			try (Statement statement = connection.createStatement()) {
				statement.execute("SET LOCAL search_path TO " + SCHEMA);
			}
			new V10__product_images_to_files().migrate(new Context() {
				@Override
				public Configuration getConfiguration() {
					return configuration;
				}

				@Override
				public Connection getConnection() {
					return connection;
				}
			});
			if (commit) {
				connection.commit();
			} else {
				connection.rollback();
			}
		}
	}

	/**
	 * Mã ảnh tất định V10 dùng cho ảnh cũ, tính lại độc lập ở đây để công thức không bị đổi âm thầm (đổi thì lần chạy
	 * lại sau một lần lỗi sẽ để lại file thừa).
	 */
	private static String legacyImageId(String productId) {
		return UUID.nameUUIDFromBytes(("legacy-image:" + productId).getBytes(StandardCharsets.UTF_8)).toString();
	}

	private Path fileOf(String productId, String extension) {
		return storage.resolve("products").resolve(productId)
				.resolve(legacyImageId(productId) + "." + extension);
	}

	private List<Path> allFiles() throws IOException {
		try (Stream<Path> paths = Files.walk(storage)) {
			return paths.filter(Files::isRegularFile).sorted().toList();
		}
	}

	private List<Map<String, Object>> imageRows() {
		return jdbc.queryForList("SELECT * FROM " + SCHEMA + ".ProductImage ORDER BY productID");
	}

	private boolean imageColumnExists() {
		return jdbc.queryForObject("SELECT count(*) FROM information_schema.columns WHERE table_schema = ? "
				+ "AND table_name = 'product' AND column_name = 'image'", Integer.class, SCHEMA) == 1;
	}

	@Test
	void exportsEveryLegacyImageToAFileAndDropsTheColumn() throws Exception {
		LocalDateTime before = LocalDateTime.now(ZoneId.of("Asia/Ho_Chi_Minh")).minusMinutes(1);
		migrate(true);

		assertThat(Files.readAllBytes(fileOf("SP11020001", "jpg"))).isEqualTo(jpeg);
		assertThat(Files.readAllBytes(fileOf("SP11020002", "png"))).isEqualTo(png);
		// Không nhận dạng được: vẫn giữ nguyên nội dung
		assertThat(Files.readAllBytes(fileOf("SP21010001", "bin"))).isEqualTo(garbage);
		assertThat(allFiles()).hasSize(3);

		List<Map<String, Object>> rows = imageRows();
		assertThat(rows).extracting(row -> row.get("productid")).containsExactly("SP11020001", "SP11020002",
				"SP21010001");
		Map<String, Object> jpegRow = rows.get(0);
		assertThat(jpegRow.get("imageid")).isEqualTo(legacyImageId("SP11020001"));
		assertThat(jpegRow.get("filename")).isEqualTo(legacyImageId("SP11020001") + ".jpg");
		assertThat(jpegRow.get("contenttype")).isEqualTo("image/jpeg");
		assertThat(((Number) jpegRow.get("sizebytes")).intValue()).isEqualTo(jpeg.length);
		assertThat(((Number) jpegRow.get("width")).intValue()).isEqualTo(40);
		assertThat(((Number) jpegRow.get("height")).intValue()).isEqualTo(30);
		assertThat(rows.get(1).get("contenttype")).isEqualTo("image/png");
		assertThat(rows.get(2).get("contenttype")).isEqualTo("application/octet-stream");
		assertThat(rows.get(2).get("width")).isNull();
		for (Map<String, Object> row : rows) {
			assertThat(((Number) row.get("position")).intValue()).isZero();
			assertThat(row.get("createdby")).isNull();
			LocalDateTime createdAt = ((java.sql.Timestamp) row.get("createdat")).toLocalDateTime();
			assertThat(Duration.between(before, createdAt)).isBetween(Duration.ZERO, Duration.ofMinutes(3));
		}
		assertThat(imageColumnExists()).isFalse();
		assertThat(jdbc.queryForObject("SELECT count(*) FROM pg_indexes WHERE schemaname = ? "
				+ "AND indexname = 'ix_productimage_product_position'", Integer.class, SCHEMA)).isEqualTo(1);
	}

	@Test
	void rerunAfterAFailedAttemptOverwritesTheSameFiles() throws Exception {
		migrate(false); // lần chạy thất bại: transaction rollback, file đã ghi còn lại
		assertThat(imageColumnExists()).isTrue();
		assertThat(jdbc.queryForObject("SELECT count(*) FROM information_schema.tables WHERE table_schema = ? "
				+ "AND table_name = 'productimage'", Integer.class, SCHEMA)).isZero();
		Map<Path, byte[]> firstAttempt = new LinkedHashMap<>();
		for (Path file : allFiles()) {
			firstAttempt.put(file, Files.readAllBytes(file));
		}
		assertThat(firstAttempt).hasSize(3);

		migrate(true);

		List<Path> files = allFiles();
		assertThat(files).containsExactlyElementsOf(new ArrayList<>(firstAttempt.keySet()));
		for (Path file : files) {
			assertThat(Files.readAllBytes(file)).isEqualTo(firstAttempt.get(file));
		}
		assertThat(imageRows()).hasSize(3);
		assertThat(imageColumnExists()).isFalse();
	}

	@Test
	void productImageTableAcceptsAppRowsAfterMigration() throws Exception {
		migrate(true);
		jdbc.update("INSERT INTO " + SCHEMA + ".Employee (employeeID) VALUES ('NV1')");
		jdbc.update("INSERT INTO " + SCHEMA + ".ProductImage (imageID, productID, fileName, contentType, sizeBytes, "
				+ "width, height, position, createdAt, createdBy) VALUES ('x', 'SP11020001', 'x.png', 'image/png', 1, "
				+ "NULL, NULL, 1, localtimestamp, 'NV1')");
		try (Connection connection = dataSource.getConnection();
				PreparedStatement query = connection.prepareStatement("SELECT position FROM " + SCHEMA
						+ ".ProductImage WHERE productID = ? ORDER BY productID, position")) {
			query.setString(1, "SP11020001");
			try (ResultSet rows = query.executeQuery()) {
				List<Integer> positions = new ArrayList<>();
				while (rows.next()) {
					positions.add(rows.getInt(1));
				}
				assertThat(positions).containsExactly(0, 1);
			}
		}
	}

	@Test
	void flywayUpgradesAV9DatabaseWithLegacyBlobsToV10() throws Exception {
		jdbc.execute("DROP DATABASE IF EXISTS " + LEGACY_DATABASE + " WITH (FORCE)");
		jdbc.execute("CREATE DATABASE " + LEGACY_DATABASE);
		try {
			DataSource legacy = new DriverManagerDataSource("jdbc:postgresql://" + postgres.getHost() + ":"
					+ postgres.getMappedPort(5432) + "/" + LEGACY_DATABASE, postgres.getUsername(),
					postgres.getPassword());
			JdbcTemplate legacyJdbc = new JdbcTemplate(legacy);

			// CSDL đang ở V9 (bản PostgreSQL trước khi có ảnh dạng file), ảnh còn trong cột Product.image
			MigrateResult toV9 = flyway(legacy).target("9").load().migrate();
			assertThat(toV9.targetSchemaVersion).isEqualTo("9");
			assertThat(toV9.migrationsExecuted).isEqualTo(9);
			for (Object[] row : new Object[][] { { "SP11020001", "Sách JPEG", jpeg }, { "SP11020002", "Sách PNG", png },
					{ "SP21010001", "Bút ảnh hỏng", garbage }, { "SP21010002", "Bút không ảnh", null } }) {
				legacyJdbc.update("INSERT INTO Product (productID, productType, type, name, costPrice, price, VAT, "
						+ "inventory, image) VALUES (?, 'Book', 0, ?, 1000, 1400, 0, 1, ?)", row[0], row[1], row[2]);
			}

			// Chỉ tới V10 (các migration sau, như V12 voucher, không liên quan tới ảnh)
			MigrateResult toV10 = flyway(legacy).target("10").load().migrate();
			assertThat(toV10.initialSchemaVersion).isEqualTo("9");
			assertThat(toV10.targetSchemaVersion).isEqualTo("10");
			assertThat(toV10.migrationsExecuted).isEqualTo(1);

			// Thứ tự trong lịch sử Flyway: V1..V9 (SQL) rồi V10 (Java)
			List<Map<String, Object>> history = legacyJdbc.queryForList("SELECT version, type, success "
					+ "FROM flyway_schema_history WHERE version IS NOT NULL ORDER BY installed_rank");
			assertThat(history).extracting(row -> row.get("version")).containsExactly("1", "2", "3", "4", "5", "6",
					"7", "8", "9", "10");
			assertThat(history.get(8).get("type")).isEqualTo("SQL");
			assertThat(history.get(9).get("type")).isEqualTo("JDBC");
			assertThat(history).allSatisfy(row -> assertThat(row.get("success")).isEqualTo(true));

			assertThat(Files.readAllBytes(fileOf("SP11020001", "jpg"))).isEqualTo(jpeg);
			assertThat(Files.readAllBytes(fileOf("SP11020002", "png"))).isEqualTo(png);
			assertThat(Files.readAllBytes(fileOf("SP21010001", "bin"))).isEqualTo(garbage);
			assertThat(allFiles()).hasSize(3);
			List<Map<String, Object>> rows = legacyJdbc.queryForList("SELECT productID, contentType, sizeBytes, "
					+ "width, height, position, createdBy FROM ProductImage ORDER BY productID");
			assertThat(rows).extracting(row -> row.get("productid")).containsExactly("SP11020001", "SP11020002",
					"SP21010001");
			assertThat(rows).extracting(row -> row.get("contenttype")).containsExactly("image/jpeg", "image/png",
					"application/octet-stream");
			assertThat(rows).extracting(row -> ((Number) row.get("position")).intValue()).containsOnly(0);
			assertThat(rows).extracting(row -> row.get("createdby")).containsOnlyNulls();
			assertThat(((Number) rows.get(0).get("width")).intValue()).isEqualTo(40);
			assertThat(((Number) rows.get(1).get("sizebytes")).intValue()).isEqualTo(png.length);

			// Cột ảnh cũ bị xoá; ràng buộc, chỉ mục có tên cố định; chỉ mục tìm kiếm của V9 vẫn còn
			assertThat(legacyJdbc.queryForObject("SELECT count(*) FROM information_schema.columns "
					+ "WHERE table_name = 'product' AND column_name = 'image'", Integer.class)).isZero();
			assertThat(legacyJdbc.queryForList("SELECT conname FROM pg_constraint "
					+ "WHERE conrelid = 'productimage'::regclass AND contype <> 'n' ORDER BY conname", String.class))
					.containsExactly("ck_productimage_position", "ck_productimage_size", "fk_productimage_createdby",
							"fk_productimage_product", "pk_productimage");
			assertThat(legacyJdbc.queryForList("SELECT indexname FROM pg_indexes WHERE tablename IN "
					+ "('product', 'productimage') AND indexname LIKE 'ix_%' ORDER BY indexname", String.class))
					.containsExactly("ix_product_name_trgm", "ix_product_productid_pattern", "ix_product_productid_trgm",
							"ix_product_publisher_trgm", "ix_productimage_product_position");

			// Chạy lại: không còn gì phải làm
			assertThat(flyway(legacy).target("10").load().migrate().migrationsExecuted).isZero();
		} finally {
			jdbc.execute("DROP DATABASE IF EXISTS " + LEGACY_DATABASE + " WITH (FORCE)");
		}
	}

	/** Flyway cấu hình như server: migration trong classpath:db/migration, placeholder storageDir. */
	private FluentConfiguration flyway(DataSource target) {
		return Flyway.configure().dataSource(target).locations("classpath:db/migration")
				.placeholders(Map.of(V10__product_images_to_files.PLACEHOLDER, storage.toString()));
	}
}
