package com.omegabook.server.dbtool;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;

import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.MigrationInfoService;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.mssqlserver.MSSQLServerContainer;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

import com.omegabook.server.dbtool.TargetDatabases.Result;

/**
 * {@code db-transfer} từ SQL Server 2022 thật sang PostgreSQL 18 thật.
 * <ul>
 * <li>Nguồn {@code legacy}: CSDL của hệ thống cũ (schema V1, không có lịch sử Flyway) với dữ liệu
 * {@code transfer/legacy-fixture.sql}.</li>
 * <li>Nguồn {@code upgraded}: cùng dữ liệu, rồi được nâng lên V8 bằng CHÍNH các migration T-SQL gốc
 * ({@code transfer/sqlserver}, chép nguyên văn từ commit dc92a69, bản cuối trước khi chuyển sang PostgreSQL) đúng như
 * server SQL Server cũ đã làm (baseline-on-migrate ở V1), sau đó dùng tiếp một thời gian (vai trò sửa, thẻ kho, nhật
 * ký...).</li>
 * </ul>
 */
@Testcontainers(disabledWithoutDocker = true)
class TransferIntegrationTest {

	@Container
	static final MSSQLServerContainer SQL_SERVER = new MSSQLServerContainer(
			DockerImageName.parse("mcr.microsoft.com/mssql/server:2022-latest")).acceptLicense();

	@Container
	static final PostgreSQLContainer POSTGRES = TargetDatabases.container();

	/** Ảnh của SP01 trong legacy-fixture.sql. */
	private static final byte[] IMAGE = HexFormat.of().parseHex("89504E470D0A1A0A0000000D4948445200000001000000010806000000");

	/** Các bảng của hệ thống cũ (V1). */
	private static final List<String> V1_TABLES = List.of("account", "acountingvoucher", "bill", "brand", "cashcount",
			"cashcountsheet", "cashcountsheetdetail", "customer", "employee", "orderdetail", "product",
			"productpromotiondetail", "promotion", "purchaseorder", "purchaseorderdetail", "returnorder",
			"returnorderdetail", "shift", "store", "supplier");

	private static TargetDatabases targets;

	@BeforeAll
	static void sources() throws Exception {
		targets = new TargetDatabases(POSTGRES);
		execute("master", "CREATE DATABASE legacy; CREATE DATABASE upgraded; CREATE DATABASE broken; "
				+ "CREATE DATABASE failed");

		// Hệ thống cũ: bảng do Hibernate tạo, không có lịch sử Flyway.
		for (String db : List.of("legacy", "upgraded")) {
			legacySchema(db);
			execute(db, resource("transfer/legacy-fixture.sql"));
		}

		// Server SQL Server cũ nâng CSDL lên V8 (ghi mốc V1 rồi chạy V2..V8), rồi được dùng thêm một thời gian.
		Flyway.configure(TransferIntegrationTest.class.getClassLoader()).dataSource(sqlServerUrl("upgraded"),
				SQL_SERVER.getUsername(), SQL_SERVER.getPassword()).locations("classpath:transfer/sqlserver")
				.baselineOnMigrate(true).baselineVersion("1").baselineDescription("Schema của hệ thống RMI cũ")
				.target("8").load().migrate();
		execute("upgraded", """
				UPDATE Role SET description = N'Kế toán (mô tả đã sửa)' WHERE roleID = 'ACCOUNTANT';
				DELETE FROM RolePermission WHERE roleID = 'SALES_STAFF' AND permission = 'RETURN_CREATE';
				INSERT INTO Role (roleID, name, description, isAdmin) VALUES ('KHO_PHU', N'Thủ kho phụ', NULL, 0);
				INSERT INTO RolePermission (roleID, permission) VALUES ('KHO_PHU', 'STOCK_VIEW');
				INSERT INTO RoleAssignment (employeeID, roleID, storeID) VALUES ('NV03', 'KHO_PHU', 'st002');
				INSERT INTO StockMovement (storeID, productID, movementType, bucket, quantity, balanceAfter, unitCost,
					referenceID, employeeID, createdAt, note)
				VALUES ('ST001', 'SP01', 1, 0, -1, 29, 15000, 'HD02', 'NV01', '2024-05-01 10:00:00.5', N'Bán lẻ'),
					('ST001', 'SP01', 1, 0, -2, 27, 15000, 'HD03', 'NV01', '2024-05-02 10:00:00.25', N'Bán lẻ');
				DELETE FROM StockMovement WHERE referenceID = 'HD02';
				INSERT INTO AccessAudit (createdAt, actorID, action, employeeID, roleID, roleName, detail)
				VALUES ('2024-05-03 08:00:00.123456', 'NV01', 'ACCESS_CHANGED', 'NV03', 'KHO_PHU', N'Thủ kho phụ',
					N'Phân công tại cửa hàng ST002'),
				-- Nhật ký không có khoá ngoại; mã nhân viên ghi đúng như khoá chính cũ (chữ thường).
					('2024-05-04 09:00:00', 'NV01', 'PASSWORD_RESET', 'nv02', NULL, NULL, N'Đặt lại mật khẩu');
				""");

		// Một dòng hợp lệ trên SQL Server (khoá ngoại bị tắt) nhưng PostgreSQL từ chối: phải huỷ cả lần chép.
		legacySchema("broken");
		execute("broken", """
				ALTER TABLE Employee NOCHECK CONSTRAINT ALL;
				INSERT INTO Store (storeID, name, address) VALUES ('ST001', N'Cửa hàng 1', NULL);
				INSERT INTO Employee (employeeID, name, role, status, gender, storeID)
				VALUES ('NV01', N'Đặng Thị Ánh', N'Kế Toán', 1, 0, 'ST999');
				""");

		// Lịch sử Flyway có migration chạy lỗi (V2).
		Flyway.configure(TransferIntegrationTest.class.getClassLoader())
				.dataSource(sqlServerUrl("failed"), SQL_SERVER.getUsername(), SQL_SERVER.getPassword())
				.locations("classpath:transfer/sqlserver").target("2").load().migrate();
		execute("failed", "UPDATE flyway_schema_history SET success = 0 WHERE version = '2'");
	}

	@Test
	void legacyDatabaseWithoutHistoryIsCopiedThenMigratedToLatest(@TempDir Path storage) throws Exception {
		String target = targets.create("legacy");
		Result r = transfer("legacy", target, storage);

		assertThat(r.code()).as(r.toString()).isZero();
		assertThat(r.out()).contains("Không có bảng lịch sử Flyway").contains("nguồn ở V1")
				.contains("Tạo schema PostgreSQL tới V1").contains("Tổng (20 bảng)").contains("Đã ghi (COMMIT).");
		assertThat(r.err()).isEmpty();
		// Kí tự NUL bị bỏ, mã viết thường/khoảng trắng cuối được chuẩn hoá: có cảnh báo.
		assertThat(r.out()).contains("Bảng Customer, cột address: 1 giá trị có kí tự NUL")
				.contains("Bảng Customer, cột customerID: 1 mã có chữ thường")
				.contains("Bảng Bill, cột employeeID: 1 mã").contains("Bảng Shift, cột accountID: 1 mã");

		MigrationInfoService info = TargetDatabases.migrationInfo(target, storage);
		assertThat(info.pending()).isEmpty();
		assertThat(info.current().getVersion().getVersion()).isEqualTo(TargetDatabases.latestVersion(info));
		assertThat(r.out()).contains("XONG: CSDL đích ở V" + TargetDatabases.latestVersion(info));

		Map<String, Long> sourceCounts = sourceCounts("legacy");
		try (Connection c = TargetDatabases.connect(target)) {
			for (String table : V1_TABLES) {
				assertThat(TargetDatabases.count(c, table)).as(table).isEqualTo(sourceCounts.get(table));
			}

			// Chữ tiếng Việt, NUL bị bỏ, ngày.
			Map<String, Object> customer = TargetDatabases.row(c, "select * from customer where customerid = 'KH01'");
			assertThat(customer).containsEntry("name", "Đặng Văn Long").containsEntry("address", "Số 1 Lê Lợi")
					.containsEntry("score", 120).containsEntry("gender", true);
			assertThat(((java.sql.Date) customer.get("dateofbirth")).toLocalDate()).isEqualTo(LocalDate.of(1990, 1, 1));

			// Mã khoá: chuẩn hoá giống nhau ở bảng cha và bảng con nên quan hệ được giữ.
			assertThat(TargetDatabases.rows(c, "select storeid from store order by 1")).extracting(m -> m.get("storeid"))
					.containsExactly("ST001", "ST002");
			assertThat(TargetDatabases.rows(c, "select employeeid, storeid from employee order by 1"))
					.extracting(m -> m.get("employeeid") + "@" + m.get("storeid"))
					.containsExactly("NV01@ST001", "NV02@ST002", "NV03@ST001");
			assertThat(TargetDatabases.row(c, "select employeeid, customerid from bill where orderid = 'HD01'"))
					.containsEntry("employeeid", "NV01").containsEntry("customerid", "KH01");
			assertThat(TargetDatabases.row(c, "select accountid from shift")).containsEntry("accountid", "NV01");

			// bit -> boolean.
			assertThat(TargetDatabases.row(c, "select gender, status from employee where employeeid = 'NV01'"))
					.containsEntry("gender", false).containsEntry("status", true);
			assertThat(TargetDatabases.row(c, "select status from employee where employeeid = 'NV03'"))
					.containsEntry("status", false);
			assertThat(TargetDatabases.row(c, "select payment, status from bill")).containsEntry("payment", false)
					.containsEntry("status", true);
			assertThat(TargetDatabases.row(c, "select ishardcover from product where productid = 'SP01'"))
					.containsEntry("ishardcover", true);
			assertThat(TargetDatabases.rows(c, "select ischecker from cashcountsheetdetail order by employeeid"))
					.extracting(m -> m.get("ischecker")).containsExactly(true, false);

			// datetime2(6) -> timestamp(6) giữ micro giây.
			assertThat(TargetDatabases.row(c, "select orderat from bill").get("orderat"))
					.isEqualTo(java.sql.Timestamp.valueOf(LocalDateTime.of(2024, 3, 1, 18, 39, 25, 123_456_000)));
			assertThat(TargetDatabases.row(c, "select dateofbirth from employee where employeeid = 'NV02'")
					.get("dateofbirth")).isEqualTo(java.sql.Timestamp.valueOf("1995-05-06 07:08:09.123456"));

			// varbinary -> bytea; xuống dòng trong nvarchar(max); cột varchar cũ giữ chữ đã mất dấu như SQL Server.
			assertThat(TargetDatabases.imageKept(c, storage, "SP01", IMAGE)).isTrue();
			assertThat(TargetDatabases.row(c, "select description from product where productid = 'SP01'"))
					.containsEntry("description", "Dòng 1\r\nDòng 2");
			assertThat(TargetDatabases.row(c, "select color from product where productid = 'SP02'"))
					.containsEntry("color", "Ðen");
			assertThat(TargetDatabases.row(c, "select reason from returnorder")).containsEntry("reason", "L?i in");

			// Migration V2+ đã chạy trên dữ liệu đã chép (giống server nâng cấp CSDL đang chạy).
			assertThat(TargetDatabases.row(c, "select onhand from stocklevel where storeid = 'ST001' and productid = 'SP01'"))
					.containsEntry("onhand", 30);
			assertThat(TargetDatabases.rows(c, "select employeeid, roleid, storeid from roleassignment"))
					.extracting(m -> m.get("employeeid") + ":" + m.get("roleid") + "@" + m.get("storeid"))
					.containsExactlyInAnyOrder("NV01:STORE_MANAGER@ST001", "NV01:CHAIN_VIEWER@null",
							"NV02:SALES_STAFF@ST002", "NV03:ACCOUNTANT@null");
			assertThat(TargetDatabases.rows(c, "select registerid from register order by 1"))
					.extracting(m -> m.get("registerid")).containsExactly("ST001-Q1", "ST002-Q1");
			// Tìm kiếm không dấu của server chạy được trên dữ liệu đã chép.
			assertThat(TargetDatabases.rows(c, "select customerid from customer where omega_fold(name) like omega_fold(?)",
					"%dang van%")).extracting(m -> m.get("customerid")).containsExactly("KH01");
		}
	}

	@Test
	void databaseUpgradedToV8ByTheOldServerIsCopiedExactly(@TempDir Path storage) throws Exception {
		String target = targets.create("upgraded");
		Result r = transfer("upgraded", target, storage);

		assertThat(r.code()).as(r.toString()).isZero();
		assertThat(r.out()).contains("mốc BASELINE V1").contains("nguồn ở V8").contains("Tạo schema PostgreSQL tới V8")
				// Dòng mẫu do migration tạo ở đích được thay bằng dòng của nguồn (đã sửa).
				.contains("dòng mẫu do migration tạo ở bảng Role");

		MigrationInfoService info = TargetDatabases.migrationInfo(target, storage);
		assertThat(info.pending()).isEmpty();
		assertThat(info.current().getVersion().getVersion()).isEqualTo(TargetDatabases.latestVersion(info));

		Map<String, Long> sourceCounts = sourceCounts("upgraded");
		assertThat(sourceCounts).hasSizeGreaterThan(40);
		try (Connection c = TargetDatabases.connect(target)) {
			for (Map.Entry<String, Long> e : sourceCounts.entrySet()) {
				assertThat(copiedCount(c, e.getKey())).as(e.getKey()).isEqualTo(e.getValue());
			}
			// Mọi bảng đều chép đúng nguyên văn, không chỉ đúng số dòng.
			for (String table : List.of("role", "rolepermission", "roleassignment", "stockmovement", "stocklevel",
					"register", "accessaudit", "promotion", "shift", "returnorder", "purchaseorder", "store")) {
				assertThat(targetRows(c, table)).as(table).isEqualTo(normalizedSourceRows("upgraded", table));
			}
			// Migration sau V8 chạy trên dữ liệu đã chép: V11 cho vai trò mẫu Cửa hàng trưởng quyền PRODUCT_IMPORT,
			// V12 quyền VOUCHER_MANAGE.
			assertThat(TargetDatabases.rows(c, "select roleid from rolepermission where permission = 'PRODUCT_IMPORT'"))
					.extracting(m -> m.get("roleid")).containsExactly("STORE_MANAGER");
			assertThat(TargetDatabases.rows(c, "select roleid from rolepermission where permission = 'VOUCHER_MANAGE'"))
					.extracting(m -> m.get("roleid")).containsExactly("STORE_MANAGER");
			assertThat(TargetDatabases.rows(c, "select roleid from rolepermission where permission = 'DEVICE_MANAGE'"))
					.extracting(m -> m.get("roleid")).containsExactly("STORE_MANAGER");
			assertThat(TargetDatabases.row(c, "select description from role where roleid = 'ACCOUNTANT'"))
					.containsEntry("description", "Kế toán (mô tả đã sửa)");
			assertThat(TargetDatabases.rows(c, "select 1 from rolepermission where roleid = 'SALES_STAFF' "
					+ "and permission = 'RETURN_CREATE'")).isEmpty();
			assertThat(TargetDatabases.row(c, "select storeid from roleassignment where roleid = 'KHO_PHU'"))
					.containsEntry("storeid", "ST002");
			// Cột mã không có khoá ngoại cũng được chuẩn hoá như khoá chính nó trỏ tới.
			assertThat(r.out()).contains("Bảng AccessAudit, cột employeeID: 1 mã");
			assertThat(TargetDatabases.row(c, "select employeeid from accessaudit where action = 'PASSWORD_RESET'"))
					.containsEntry("employeeid", "NV02");

			// Bộ đếm identity tiếp tục sau mã lớn nhất của nguồn (không phải sau số dòng: nguồn có lỗ hổng do xoá).
			long maxMovement = sourceLong("upgraded", "SELECT MAX(movementID) FROM StockMovement");
			assertThat(sourceLong("upgraded", "SELECT COUNT(*) FROM StockMovement")).isLessThan(maxMovement);
			assertThat(insertMovement(c)).isEqualTo(maxMovement + 1);
			long maxAudit = sourceLong("upgraded", "SELECT MAX(auditID) FROM AccessAudit");
			assertThat(TargetDatabases.row(c, """
					insert into accessaudit (createdat, action, detail) values (localtimestamp, 'TEST', 'mới')
					returning auditid""").get("auditid")).isEqualTo(maxAudit + 1);
			long maxAssignment = sourceLong("upgraded", "SELECT MAX(assignmentID) FROM RoleAssignment");
			assertThat(TargetDatabases.row(c, """
					insert into roleassignment (employeeid, roleid, storeid) values ('NV02', 'KHO_PHU', 'ST001')
					returning assignmentid""").get("assignmentid")).isEqualTo(maxAssignment + 1);
		}
	}

	@Test
	void refusesATargetThatIsNotEmpty(@TempDir Path storage) throws Exception {
		String target = targets.create("notempty");
		try (Connection c = TargetDatabases.connect(target); Statement st = c.createStatement()) {
			st.execute("create table ghi_chu (id integer)");
		}
		Result r = transfer("legacy", target, storage);

		assertThat(r.code()).isEqualTo(1);
		assertThat(r.err()).contains("CSDL đích không trống (đã có public.ghi_chu)");
		try (Connection c = TargetDatabases.connect(target)) {
			assertThat(TargetDatabases.rows(c, "select table_name from information_schema.tables "
					+ "where table_schema = 'public'")).extracting(m -> m.get("table_name")).containsExactly("ghi_chu");
		}
	}

	@Test
	void failedMigrationInTheSourceHistoryStopsBeforeTouchingTheTarget(@TempDir Path storage) throws Exception {
		String target = targets.create("failed");
		Result r = transfer("failed", target, storage);

		assertThat(r.code()).isEqualTo(1);
		assertThat(r.err()).contains("migration chạy lỗi: V2 \"catalog\"");
		assertThat(r.err()).doesNotContain("DROP DATABASE"); // đích chưa bị đụng tới
		try (Connection c = TargetDatabases.connect(target)) {
			assertThat(TargetDatabases.rows(c, "select 1 from information_schema.tables where table_schema = 'public'"))
					.isEmpty();
		}
	}

	@Test
	void rowRejectedByPostgresqlRollsBackTheWholeCopy(@TempDir Path storage) throws Exception {
		String target = targets.create("broken");
		Result r = transfer("broken", target, storage);

		assertThat(r.code()).isEqualTo(1);
		assertThat(r.err()).contains("Ghi bảng Employee vào PostgreSQL lỗi").contains("fkf8aqi41bvij6mpo61rgfi8uej")
				.contains("KHÔNG có dữ liệu nào được ghi").contains("DROP DATABASE");
		try (Connection c = TargetDatabases.connect(target)) {
			// Schema V1 đã tạo, nhưng bảng Store (chép trước Employee) không có dòng nào: cả giao dịch đã huỷ.
			assertThat(TargetDatabases.count(c, "store")).isZero();
			assertThat(TargetDatabases.row(c, "select max(version) as v from flyway_schema_history"))
					.containsEntry("v", "1");
		}
	}

	private static Result transfer(String sourceDb, String target, Path storage) {
		return TargetDatabases.run(TargetDatabases.env(target, storage, SQL_SERVER.getPassword()), "db-transfer",
				"--source-url=" + sqlServerUrl(sourceDb), "--source-user=" + SQL_SERVER.getUsername());
	}

	private static long insertMovement(Connection c) throws SQLException {
		return (Long) TargetDatabases.row(c, """
				insert into stockmovement (storeid, productid, movementtype, bucket, quantity, balanceafter, unitcost,
					createdat)
				values ('ST001', 'SP01', 1, 0, -1, 26, 15000, localtimestamp) returning movementid""").get("movementid");
	}

	/**
	 * Dòng mà migration sau V8 thêm vào bảng đã chép (không có ở nguồn V8), theo tên bảng chữ thường: V11 cho vai trò
	 * mẫu Cửa hàng trưởng quyền PRODUCT_IMPORT, V12 quyền VOUCHER_MANAGE, V15 quyền đối soát và xác nhận tay thanh toán
	 * qua cổng, V16 quyền đăng kí máy quầy web, V17 quyền phiếu thu, phiếu chi quỹ tiền mặt.
	 */
	private static final Map<String, String> ADDED_AFTER_V8 = Map.of("rolepermission", "permission IN "
			+ "('PRODUCT_IMPORT', 'VOUCHER_MANAGE', 'PAYMENT_RECONCILE', 'PAYMENT_MANUAL_CONFIRM', 'DEVICE_MANAGE', "
			+ "'PETTY_CASH_VIEW', 'PETTY_CASH_CREATE', 'PETTY_CASH_APPROVE')");

	/**
	 * Cột mà migration sau V8 thêm vào bảng đã chép (không có ở nguồn), giá trị lấy mặc định của migration: V13 thêm
	 * số điện thoại, trạng thái, mốc thời gian cho cửa hàng; V14 thêm ứng dụng, phiên bản, nền tảng của máy cho phiên
	 * đăng nhập (trống); V16 thêm máy quầy web của phiên đăng nhập (trống).
	 */
	private static final Map<String, java.util.Set<String>> COLUMNS_ADDED_AFTER_V8 = Map.of("store",
			java.util.Set.of("phonenumber", "active", "createdat", "updatedat", "deactivatedat"), "shift",
			java.util.Set.of("clientapp", "clientversion", "clientplatform", "deviceid"));

	/** Bộ lọc bỏ các dòng của {@link #ADDED_AFTER_V8}. */
	private static String copiedOnly(String table) {
		String added = ADDED_AFTER_V8.get(table.toLowerCase());
		return added == null ? "" : " where not (" + added + ")";
	}

	/** Số dòng chép từ nguồn (bỏ dòng do migration sau V8 thêm). */
	private static long copiedCount(Connection c, String table) throws SQLException {
		return ((Number) TargetDatabases.row(c, "select count(*) as n from " + table + copiedOnly(table)).get("n"))
				.longValue();
	}

	/**
	 * Các dòng của bảng ở đích (bỏ dòng do migration sau V8 thêm), mỗi dòng một chuỗi "cột=giá trị" theo tên cột, đã
	 * sắp xếp.
	 */
	private static List<String> targetRows(Connection c, String table) throws SQLException {
		List<String> rows = new ArrayList<>();
		java.util.Set<String> added = COLUMNS_ADDED_AFTER_V8.getOrDefault(table.toLowerCase(), java.util.Set.of());
		for (Map<String, Object> row : TargetDatabases.rows(c, "select * from " + table + copiedOnly(table))) {
			if (added.contains("active")) {
				assertThat(row.get("active")).as(table + ": cửa hàng chép sang đang hoạt động").isEqualTo(Boolean.TRUE);
			}
			row.keySet().removeAll(added);
			rows.add(render(row, false));
		}
		rows.sort(null);
		return rows;
	}

	/** Như {@link #targetRows} nhưng đọc từ SQL Server, chuẩn hoá mã khoá như lệnh chuyển (chữ hoa, bỏ khoảng trắng cuối). */
	private static List<String> normalizedSourceRows(String db, String table) throws SQLException {
		List<String> rows = new ArrayList<>();
		try (Connection c = DriverManager.getConnection(sqlServerUrl(db), SQL_SERVER.getUsername(),
				SQL_SERVER.getPassword()); Statement st = c.createStatement();
				ResultSet rs = st.executeQuery("SELECT * FROM " + table)) {
			int n = rs.getMetaData().getColumnCount();
			while (rs.next()) {
				Map<String, Object> row = new LinkedHashMap<>();
				for (int i = 1; i <= n; i++) {
					row.put(rs.getMetaData().getColumnLabel(i).toLowerCase(), rs.getObject(i));
				}
				rows.add(render(row, true));
			}
		}
		rows.sort(null);
		return rows;
	}

	private static String render(Map<String, Object> row, boolean normalizeKeys) {
		StringBuilder sb = new StringBuilder();
		for (String column : new TreeSet<>(row.keySet())) {
			Object v = row.get(column);
			if (v instanceof String s && normalizeKeys && (column.endsWith("id") || column.endsWith("by"))) {
				v = ColumnConverter.normalizeKey(s);
			} else if (v instanceof java.math.BigDecimal decimal) {
				v = decimal.stripTrailingZeros().toPlainString();
			} else if (v instanceof Number number && !(v instanceof Double) && !(v instanceof Float)) {
				v = number.longValue();
			} else if (v instanceof java.sql.Timestamp ts) {
				v = ts.toLocalDateTime();
			} else if (v instanceof java.sql.Date d) {
				v = d.toLocalDate();
			} else if (v instanceof byte[] bytes) {
				v = HexFormat.of().formatHex(bytes);
			}
			sb.append(column).append('=').append(v).append("; ");
		}
		return sb.toString();
	}

	private static Map<String, Long> sourceCounts(String db) throws SQLException {
		Map<String, Long> counts = new LinkedHashMap<>();
		try (Connection c = DriverManager.getConnection(sqlServerUrl(db), SQL_SERVER.getUsername(),
				SQL_SERVER.getPassword()); Statement st = c.createStatement()) {
			List<String> tables = new ArrayList<>();
			try (ResultSet rs = st.executeQuery("SELECT TABLE_NAME FROM INFORMATION_SCHEMA.TABLES WHERE TABLE_TYPE = "
					+ "'BASE TABLE' AND TABLE_NAME <> 'flyway_schema_history'")) {
				while (rs.next()) {
					tables.add(rs.getString(1));
				}
			}
			for (String table : tables) {
				try (ResultSet rs = st.executeQuery("SELECT COUNT_BIG(*) FROM [" + table + "]")) {
					rs.next();
					counts.put(table.toLowerCase(), rs.getLong(1));
				}
			}
		}
		return counts;
	}

	private static long sourceLong(String db, String sql) throws SQLException {
		try (Connection c = DriverManager.getConnection(sqlServerUrl(db), SQL_SERVER.getUsername(),
				SQL_SERVER.getPassword()); Statement st = c.createStatement(); ResultSet rs = st.executeQuery(sql)) {
			rs.next();
			return rs.getLong(1);
		}
	}

	/** Bảng của hệ thống cũ (V1 T-SQL gốc), không để lại lịch sử Flyway: đúng như CSDL do Hibernate cũ tạo. */
	private static void legacySchema(String db) throws SQLException {
		Flyway.configure(TransferIntegrationTest.class.getClassLoader())
				.dataSource(sqlServerUrl(db), SQL_SERVER.getUsername(), SQL_SERVER.getPassword())
				.locations("classpath:transfer/sqlserver").target("1").load().migrate();
		execute(db, "DROP TABLE flyway_schema_history");
	}

	private static String sqlServerUrl(String db) {
		return SQL_SERVER.getJdbcUrl() + ";databaseName=" + db + ";trustServerCertificate=true";
	}

	private static void execute(String db, String sql) throws SQLException {
		try (Connection c = DriverManager.getConnection(sqlServerUrl(db), SQL_SERVER.getUsername(),
				SQL_SERVER.getPassword()); Statement st = c.createStatement()) {
			st.execute(sql);
		}
	}

	private static String resource(String path) throws IOException {
		try (InputStream in = TransferIntegrationTest.class.getClassLoader().getResourceAsStream(path)) {
			if (in == null) {
				throw new IOException("Không thấy " + path);
			}
			return new String(in.readAllBytes(), StandardCharsets.UTF_8);
		}
	}
}
