package com.omegabook.server.dbtool;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URISyntaxException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.util.HexFormat;
import java.util.Map;

import org.flywaydb.core.api.MigrationInfoService;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import com.omegabook.server.dbtool.TargetDatabases.Result;

/** {@code db-load-sample} với PostgreSQL 18 thật và file mẫu nhỏ {@code transfer/tiny-sample.sql}. */
@Testcontainers(disabledWithoutDocker = true)
class LoadSampleIntegrationTest {

	@Container
	static final PostgreSQLContainer POSTGRES = TargetDatabases.container();

	private static TargetDatabases targets;
	private static Path sample;

	@BeforeAll
	static void setUp() throws URISyntaxException {
		targets = new TargetDatabases(POSTGRES);
		sample = Path.of(LoadSampleIntegrationTest.class.getClassLoader().getResource("transfer/tiny-sample.sql").toURI());
	}

	@Test
	void loadsTheSampleIntoAnEmptyDatabaseThenMigratesToLatest(@TempDir Path storage) throws Exception {
		String target = targets.create("sample");
		Result r = load(target, storage, sample);

		assertThat(r.code()).as(r.toString()).isZero();
		assertThat(r.out()).contains("CSDL đích trống.").contains("Tạo schema V1")
				.contains("Chạy 8 câu lệnh của file mẫu trong một giao dịch").contains("10 dòng được thêm/sửa")
				.contains("Đã ghi (COMMIT).");
		assertThat(r.err()).isEmpty();

		MigrationInfoService info = TargetDatabases.migrationInfo(target, storage);
		assertThat(info.pending()).isEmpty();
		assertThat(info.current().getVersion().getVersion()).isEqualTo(TargetDatabases.latestVersion(info));
		assertThat(r.out()).contains("XONG: CSDL đích ở V" + TargetDatabases.latestVersion(info));

		try (Connection c = TargetDatabases.connect(target)) {
			assertThat(TargetDatabases.count(c, "store")).isEqualTo(2);
			assertThat(TargetDatabases.count(c, "employee")).isEqualTo(2);
			assertThat(TargetDatabases.count(c, "customer")).isEqualTo(2);
			assertThat(TargetDatabases.row(c, "select name from store where storeid = 'ST001'"))
					.containsEntry("name", "OmegaBook; Nguyễn Văn Bảo");
			assertThat(TargetDatabases.row(c, "select name, address from customer where customerid = 'KH01'"))
					.containsEntry("name", "O'Brien Đặng").containsEntry("address", "Số 1; Lê Lợi");
			assertThat(TargetDatabases.row(c, "select gender, status from employee where employeeid = 'NV02'"))
					.containsEntry("gender", true).containsEntry("status", true);
			assertThat(TargetDatabases.row(c, "select orderat from bill").get("orderat"))
					.isEqualTo(java.sql.Timestamp.valueOf("2024-03-01 18:39:25.226667"));
			assertThat(TargetDatabases.imageKept(c, storage, "SP01", HexFormat.of().parseHex("89504e470d0a1a0a00")))
					.isTrue();
			// Dữ liệu mẫu đi qua mọi migration như dữ liệu thật: tồn kho theo cửa hàng (V4), phân quyền (V5), quầy (V7).
			assertThat(TargetDatabases.row(c, "select onhand from stocklevel where storeid = 'ST001' and productid = 'SP01'"))
					.containsEntry("onhand", 30);
			assertThat(TargetDatabases.rows(c, "select roleid from roleassignment where employeeid = 'NV01'"))
					.extracting(m -> m.get("roleid")).containsExactlyInAnyOrder("STORE_MANAGER", "CHAIN_VIEWER");
			assertThat(TargetDatabases.count(c, "register")).isEqualTo(2);
		}
	}

	@Test
	void failingStatementRollsBackTheWholeFile(@TempDir Path storage) throws Exception {
		Path broken = storage.resolve("hong.sql");
		Files.writeString(broken, """
				INSERT INTO Store (storeID, name) VALUES ('ST001', 'Cửa hàng 1');
				-- khoá ngoại tới cửa hàng không có
				INSERT INTO Employee (employeeID, name, status, gender, storeID)
				VALUES ('NV01', 'Đặng Thị Ánh', true, false, 'ST999');
				""");
		String target = targets.create("broken");
		Result r = load(target, storage, broken);

		assertThat(r.code()).isEqualTo(1);
		assertThat(r.err()).contains("Câu lệnh ở dòng 3 của hong.sql lỗi").contains("fkf8aqi41bvij6mpo61rgfi8uej")
				.contains("KHÔNG có dữ liệu nào được ghi").contains("DROP DATABASE");
		try (Connection c = TargetDatabases.connect(target)) {
			assertThat(TargetDatabases.count(c, "store")).isZero();
			assertThat(TargetDatabases.row(c, "select max(version) as v from flyway_schema_history"))
					.containsEntry("v", "1");
		}
	}

	@Test
	void refusesATargetThatIsNotEmpty(@TempDir Path storage) throws Exception {
		String target = targets.create("twice");
		assertThat(load(target, storage, sample).code()).isZero();
		long stores;
		try (Connection c = TargetDatabases.connect(target)) {
			stores = TargetDatabases.count(c, "store");
		}

		Result again = load(target, storage, sample);
		assertThat(again.code()).isEqualTo(1);
		assertThat(again.err()).contains("CSDL đích không trống");
		try (Connection c = TargetDatabases.connect(target)) {
			assertThat(TargetDatabases.count(c, "store")).isEqualTo(stores);
		}
	}

	private static Result load(String target, Path storage, Path file) {
		Map<String, String> env = TargetDatabases.env(target, storage, null);
		return TargetDatabases.run(env, "db-load-sample", file.toString());
	}
}
