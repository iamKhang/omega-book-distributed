package com.omegabook.server.dbtool;

import java.io.PrintStream;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;

import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.MigrationVersion;

import com.omegabook.server.dbtool.Schema.ForeignKey;
import com.omegabook.server.dbtool.Schema.SourceColumn;
import com.omegabook.server.dbtool.Schema.SourceTable;
import com.omegabook.server.dbtool.Schema.TargetColumn;
import com.omegabook.server.dbtool.Schema.TargetTable;
import com.omegabook.server.dbtool.SourceVersion.HistoryRow;

/**
 * {@code db-transfer}: chép một CSDL SQL Server (hệ thống cũ = V1, hoặc đã được server SQL Server nâng lên V2..V8)
 * sang một CSDL PostgreSQL TRỐNG.
 * <ol>
 * <li>Đọc phiên bản N của nguồn từ lịch sử Flyway của nó ({@link SourceVersion}).</li>
 * <li>Kiểm tra đích trống.</li>
 * <li>Flyway tạo schema PostgreSQL đúng tới VN (cùng migration, cùng cấu hình với server): ở mỗi phiên bản, schema
 * PostgreSQL có cùng bảng, cột như SQL Server.</li>
 * <li>Đối chiếu bảng, cột theo tên (không phân biệt hoa thường) và kiểu; lệch là dừng, liệt kê hết.</li>
 * <li>Trong MỘT giao dịch ở đích: xoá dữ liệu mẫu do migration tạo (ví dụ vai trò mẫu của V5; nguồn ở VN đã có chúng),
 * chép mọi bảng theo thứ tự khoá ngoại theo lô ~500 dòng, kiểm tra số dòng từng bảng, đặt lại bộ đếm identity rồi
 * COMMIT. Lỗi ở bất kỳ đâu: không dòng nào được ghi.</li>
 * <li>Flyway migrate đích lên bản mới nhất: các migration sau VN biến đổi dữ liệu y như khi server nâng cấp một CSDL
 * đang chạy.</li>
 * </ol>
 */
final class TransferCommand extends DataCommand {

	private static final int BATCH_ROWS = 500;
	private static final long BATCH_BYTES = 16L * 1024 * 1024;

	/**
	 * Cột chứa mã của bảng khác nhưng cố ý không có khoá ngoại ("bảng.cột", chữ thường): nhật ký phân quyền giữ mã cả
	 * khi nhân viên, vai trò đã bị xoá; số chứng từ của thẻ kho, sổ công nợ trỏ tới nhiều loại chứng từ. Chuẩn hoá như
	 * cột khoá để vẫn khớp với mã ở bảng gốc (đã được chuẩn hoá) và với bộ lọc theo mã của server.
	 */
	static final Set<String> ID_COLUMNS_WITHOUT_FOREIGN_KEY = Set.of("accessaudit.actorid", "accessaudit.employeeid",
			"accessaudit.roleid", "stockmovement.referenceid", "suppliertransaction.referenceid");

	/** Kế hoạch chép một bảng: cột đích (trừ cột tính toán) và cột nguồn tương ứng, cùng thứ tự. */
	private record TablePlan(SourceTable source, TargetTable target, List<TargetColumn> targetColumns,
			List<SourceColumn> sourceColumns, Set<String> keyColumns) {
	}

	/** Kết quả chép một bảng để in bảng tổng kết. */
	private record TableResult(String name, long sourceRows, long targetRows, List<String> notes) {
	}

	TransferCommand(DbToolArgs args, ToolConfig config, PrintStream out) {
		super(args, config, out, 6);
	}

	@Override
	void run() throws Exception {
		ToolConfig.Connect sourceConnect = config.source(args);
		ToolConfig.Connect targetConnect = config.target(args);
		FlywaySettings flyway = config.flyway();
		printHeader("db-transfer: chép dữ liệu từ CSDL SQL Server cũ sang CSDL PostgreSQL trống",
				"Nguồn: " + sourceConnect, "Đích:  " + targetConnect);

		try (SourceDatabase source = SourceDatabase.open(sourceConnect);
				TargetDatabase target = TargetDatabase.open(targetConnect)) {

			step(1, "Đọc phiên bản schema của CSDL nguồn");
			info(source.describe());
			List<HistoryRow> history;
			int version;
			if (source.hasTable(flyway.table())) {
				history = source.history(flyway.table());
				version = SourceVersion.fromHistory(history);
				boolean baseline = history.stream().anyMatch(r -> "BASELINE".equals(r.type()));
				info("Lịch sử Flyway (" + flyway.table() + ") có " + history.size() + " dòng"
						+ (baseline ? ", mốc BASELINE V1 (CSDL của hệ thống cũ được server SQL Server ghi nhận)" : "")
						+ ": nguồn ở V" + version + ".");
			} else {
				history = List.of();
				if (source.tables().isEmpty()) {
					throw new DbToolException("CSDL nguồn không có bảng nào: không có gì để chuyển.");
				}
				version = 1;
				info("Không có bảng lịch sử Flyway (" + flyway.table() + "): CSDL của hệ thống cũ, chưa từng chạy server "
						+ "mới: nguồn ở V1.");
			}

			step(2, "Kiểm tra CSDL đích");
			info(target.describe());
			requireEmpty(target);

			step(3, "Tạo schema PostgreSQL tới V" + version + " (Flyway, cùng migration và cấu hình với server)");
			Flyway toSourceVersion = flyway(targetConnect, MigrationVersion.fromVersion(String.valueOf(version)));
			Map<Integer, String> descriptions = descriptions(toSourceVersion);
			for (int v = 1; v <= version; v++) {
				if (!descriptions.containsKey(v)) {
					throw new DbToolException("Không thấy migration PostgreSQL V" + v + " trong " + flyway.locations() + ".");
				}
			}
			SourceVersion.checkDescriptions(history, descriptions);
			markTargetChanged();
			migrate(toSourceVersion);

			step(4, "Đối chiếu bảng và cột của nguồn (V" + version + ") với đích");
			Map<String, TargetTable> targetTables = target.tables(flyway.tableLowerCase());
			Map<String, SourceTable> sourceTables = new LinkedHashMap<>(source.tables());
			sourceTables.remove(Schema.key(flyway.table()));
			List<ForeignKey> foreignKeys = target.foreignKeys();
			Map<String, TablePlan> plans = plan(sourceTables, targetTables, foreignKeys, target.primaryKeyColumns(),
					version);
			TableOrder.Result order = TableOrder.sort(plans.keySet(),
					foreignKeys.stream().map(fk -> new TableOrder.Edge(fk.child(), fk.parent())).toList());
			if (!order.cycles().isEmpty()) {
				throw new DbToolException("Khoá ngoại tạo chu trình giữa các bảng " + order.cycles()
						+ ": không có thứ tự chép nào thoả mọi khoá ngoại, lệnh không chép được.");
			}
			info(plans.size() + " bảng khớp tên, cột và kiểu. Thứ tự chép theo khoá ngoại (bảng cha trước).");

			step(5, "Chép dữ liệu trong một giao dịch");
			List<TableResult> results = copyAll(source, target, plans, order.order());

			step(6, "Migrate CSDL đích lên bản mới nhất");
			markCommitted(version);
			String finalVersion = migrate(flyway(targetConnect, null));

			out.println();
			out.println("Tổng kết (số dòng đã chép, trước khi migrate lên bản mới nhất):");
			List<List<String>> rows = new ArrayList<>();
			long totalSource = 0;
			long totalTarget = 0;
			for (TableResult r : results) {
				rows.add(List.of(r.name(), number(r.sourceRows()), number(r.targetRows()), String.join("; ", r.notes())));
				totalSource += r.sourceRows();
				totalTarget += r.targetRows();
			}
			rows.add(List.of("Tổng (" + results.size() + " bảng)", number(totalSource), number(totalTarget), ""));
			printTable(List.of("Bảng", "Nguồn", "Đích", "Ghi chú"), rows, new boolean[] { false, true, true, false });
			printWarnings();
			out.println();
			out.println("XONG: CSDL đích ở V" + finalVersion + ", dữ liệu của nguồn (V" + version + ") đã được chép đủ.");
		}
	}

	private Map<String, TablePlan> plan(Map<String, SourceTable> sourceTables, Map<String, TargetTable> targetTables,
			List<ForeignKey> foreignKeys, Map<String, Set<String>> primaryKeys, int version) {
		Map<String, Set<String>> keyColumns = new LinkedHashMap<>();
		primaryKeys.forEach((t, cols) -> keyColumns.computeIfAbsent(t, k -> new HashSet<>()).addAll(cols));
		for (ForeignKey fk : foreignKeys) {
			keyColumns.computeIfAbsent(fk.child(), k -> new HashSet<>()).addAll(fk.childColumns());
			keyColumns.computeIfAbsent(fk.parent(), k -> new HashSet<>()).addAll(fk.parentColumns());
		}
		for (String column : ID_COLUMNS_WITHOUT_FOREIGN_KEY) {
			int dot = column.indexOf('.');
			keyColumns.computeIfAbsent(column.substring(0, dot), k -> new HashSet<>()).add(column.substring(dot + 1));
		}

		List<String> problems = new ArrayList<>();
		Map<String, TablePlan> plans = new LinkedHashMap<>();
		for (TargetTable target : targetTables.values()) {
			SourceTable source = sourceTables.get(Schema.key(target.name()));
			if (source == null) {
				problems.add("bảng " + target.name() + " có ở đích (V" + version + ") nhưng không có ở nguồn");
				continue;
			}
			List<TargetColumn> targetColumns = new ArrayList<>();
			List<SourceColumn> sourceColumns = new ArrayList<>();
			for (TargetColumn tc : target.columns()) {
				SourceColumn sc = source.column(tc.name());
				if (tc.generated()) {
					continue; // PostgreSQL tự tính
				}
				if (sc == null) {
					problems.add("bảng " + source.name() + ": cột đích " + tc.name() + " không có cột nguồn tương ứng");
					continue;
				}
				String incompatible = ColumnConverter.incompatibility(sc, tc);
				if (incompatible != null) {
					problems.add("bảng " + source.name() + ", cột " + sc.name() + ": " + incompatible);
					continue;
				}
				targetColumns.add(tc);
				sourceColumns.add(sc);
			}
			for (SourceColumn sc : source.columns()) {
				if (target.column(sc.name()) == null) {
					problems.add("bảng " + source.name() + ": cột nguồn " + sc.name() + " (" + sc.dataType()
							+ ") sẽ bị mất vì đích không có cột này");
				}
			}
			plans.put(target.name(), new TablePlan(source, target, targetColumns, sourceColumns,
					keyColumns.getOrDefault(target.name(), Set.of())));
		}
		Set<String> sourceOnly = new TreeSet<>();
		sourceTables.forEach((key, table) -> {
			if (!targetTables.containsKey(key)) {
				sourceOnly.add(table.name());
			}
		});
		if (!problems.isEmpty()) {
			throw new DbToolException("Schema của nguồn không khớp schema PostgreSQL V" + version + " (" + problems.size()
					+ " chỗ):\n    - " + String.join("\n    - ", problems));
		}
		for (String name : sourceOnly) {
			warn("Bảng " + name + " chỉ có ở nguồn (không thuộc schema của server): bỏ qua, không chép.");
		}
		return plans;
	}

	private List<TableResult> copyAll(SourceDatabase source, TargetDatabase target, Map<String, TablePlan> plans,
			List<String> order) throws SQLException {
		info("Đọc nguồn trong một giao dịch mức " + source.beginConsistentRead()
				+ " (mọi bảng được đọc tại cùng một thời điểm).");
		Connection connection = target.connection();
		connection.setAutoCommit(false);

		Map<String, Long> deleted = new LinkedHashMap<>();
		for (String table : order.reversed()) {
			long rows = target.deleteAll(table);
			if (rows > 0) {
				deleted.put(table, rows);
				info("Xoá " + number(rows) + " dòng mẫu do migration tạo ở bảng " + plans.get(table).source().name()
						+ " (nguồn ở cùng phiên bản đã có các dòng này, có thể đã được sửa).");
			}
		}

		List<TableResult> results = new ArrayList<>();
		List<String> mismatches = new ArrayList<>();
		int index = 0;
		for (String table : order) {
			TablePlan plan = plans.get(table);
			long started = System.nanoTime();
			long sourceRows = source.count(plan.source());
			List<ColumnConverter> converters = new ArrayList<>();
			for (int i = 0; i < plan.targetColumns().size(); i++) {
				TargetColumn tc = plan.targetColumns().get(i);
				converters.add(ColumnConverter.of(plan.sourceColumns().get(i), tc, plan.keyColumns().contains(tc.name())));
			}
			long read = copy(source, target, plan, converters);
			long targetRows = target.count(table);
			if (read != sourceRows || targetRows != sourceRows) {
				mismatches.add(plan.source().name() + ": nguồn " + sourceRows + ", đọc được " + read + ", đích " + targetRows);
			}

			List<String> notes = new ArrayList<>();
			if (deleted.containsKey(table)) {
				notes.add("thay " + number(deleted.get(table)) + " dòng mẫu của migration");
			}
			for (int i = 0; i < converters.size(); i++) {
				ColumnConverter converter = converters.get(i);
				String column = plan.sourceColumns().get(i).name();
				if (converter.nulStripped() > 0) {
					notes.add("bỏ kí tự NUL ở " + number(converter.nulStripped()) + " giá trị cột " + column);
					warn("Bảng " + plan.source().name() + ", cột " + column + ": " + number(converter.nulStripped())
							+ " giá trị có kí tự NUL (\\u0000), PostgreSQL không lưu được nên đã bỏ kí tự này.");
				}
				if (converter.keysNormalized() > 0) {
					notes.add("chuẩn hoá " + number(converter.keysNormalized()) + " mã cột " + column);
					warn("Bảng " + plan.source().name() + ", cột " + column + ": " + number(converter.keysNormalized())
							+ " mã có chữ thường hoặc khoảng trắng cuối đã được đưa về chữ hoa, bỏ khoảng trắng cuối "
							+ "(SQL Server coi là cùng một mã; PostgreSQL phân biệt).");
				}
			}
			results.add(new TableResult(plan.source().name(), sourceRows, targetRows, notes));
			info(String.format("[%2d/%d] %-28s %12s dòng  (%s s)", ++index, order.size(), plan.source().name(),
					number(read), seconds(System.nanoTime() - started)));
		}
		source.endRead();

		if (!mismatches.isEmpty()) {
			connection.rollback();
			throw new DbToolException("Số dòng không khớp, đã huỷ giao dịch (nguồn có bị ghi trong lúc chép?): "
					+ String.join("; ", mismatches));
		}
		info("Số dòng của " + results.size() + " bảng ở đích khớp nguồn.");

		Map<String, Long> identities = target.resetIdentities(
				plans.values().stream().map(TablePlan::target).collect(Collectors.toMap(TargetTable::name, t -> t,
						(a, b) -> a, LinkedHashMap::new)));
		identities.forEach((column, next) -> info("Bộ đếm identity " + column + ": giá trị kế tiếp " + number(next)));

		connection.commit();
		info("Đã ghi (COMMIT).");
		return results;
	}

	private long copy(SourceDatabase source, TargetDatabase target, TablePlan plan, List<ColumnConverter> converters)
			throws SQLException {
		String sql = "insert into " + TargetDatabase.quote(plan.target().name()) + " ("
				+ plan.targetColumns().stream().map(c -> TargetDatabase.quote(c.name())).collect(Collectors.joining(", "))
				+ ") values (" + "?, ".repeat(converters.size() - 1) + "?)";
		try (PreparedStatement insert = target.connection().prepareStatement(sql)) {
			long[] batch = { 0, 0 }; // số dòng, số byte của lô đang gom
			long rows = source.read(plan.source(), plan.sourceColumns().stream().map(SourceColumn::name).toList(), rs -> {
				for (int i = 0; i < converters.size(); i++) {
					ColumnConverter converter = converters.get(i);
					Object value = converter.read(rs, i + 1);
					converter.bind(insert, i + 1, value);
					batch[1] += ColumnConverter.weight(value);
				}
				insert.addBatch();
				if (++batch[0] >= BATCH_ROWS || batch[1] >= BATCH_BYTES) {
					executeBatch(insert, plan);
					batch[0] = 0;
					batch[1] = 0;
				}
			});
			if (batch[0] > 0) {
				executeBatch(insert, plan);
			}
			return rows;
		}
	}

	private static void executeBatch(PreparedStatement insert, TablePlan plan) throws SQLException {
		try {
			insert.executeBatch();
		} catch (SQLException e) {
			throw new DbToolException("Ghi bảng " + plan.source().name() + " vào PostgreSQL lỗi: " + DbTool.describe(e), e);
		}
	}
}
