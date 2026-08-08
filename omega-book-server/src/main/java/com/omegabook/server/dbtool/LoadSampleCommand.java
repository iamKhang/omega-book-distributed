package com.omegabook.server.dbtool;

import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.flywaydb.core.api.MigrationVersion;

import com.omegabook.server.dbtool.Schema.TargetTable;

/**
 * {@code db-load-sample}: nạp file dữ liệu mẫu (cú pháp PostgreSQL, viết cho schema V1 như dữ liệu của hệ thống cũ)
 * vào một CSDL PostgreSQL TRỐNG cho máy dev: Flyway tạo schema V1, chạy cả file trong MỘT giao dịch, đặt lại bộ đếm
 * identity, rồi Flyway migrate lên bản mới nhất (dữ liệu mẫu đi qua mọi migration như dữ liệu thật).
 */
final class LoadSampleCommand extends DataCommand {

	/** Dữ liệu mẫu viết cho schema của hệ thống cũ. */
	private static final int SAMPLE_VERSION = 1;

	LoadSampleCommand(DbToolArgs args, ToolConfig config, PrintStream out) {
		super(args, config, out, 4);
	}

	@Override
	void run() throws Exception {
		ToolConfig.Connect targetConnect = config.target(args);
		Path file = args.sampleFile().toAbsolutePath().normalize();
		printHeader("db-load-sample: nạp dữ liệu mẫu vào CSDL PostgreSQL trống", "File: " + file,
				"Đích: " + targetConnect);
		List<SqlScript.Statement> statements = read(file);

		try (TargetDatabase target = TargetDatabase.open(targetConnect)) {
			step(1, "Kiểm tra CSDL đích");
			info(target.describe());
			requireEmpty(target);

			step(2, "Tạo schema V" + SAMPLE_VERSION + " (Flyway, cùng migration và cấu hình với server)");
			markTargetChanged();
			migrate(flyway(targetConnect, MigrationVersion.fromVersion(String.valueOf(SAMPLE_VERSION))));

			step(3, "Chạy " + number(statements.size()) + " câu lệnh của file mẫu trong một giao dịch");
			Connection connection = target.connection();
			connection.setAutoCommit(false);
			long started = System.nanoTime();
			long rows = 0;
			try (Statement st = connection.createStatement()) {
				for (SqlScript.Statement s : statements) {
					try {
						if (!st.execute(s.sql())) {
							rows += Math.max(0, st.getLargeUpdateCount());
						}
					} catch (SQLException e) {
						throw new DbToolException("Câu lệnh ở dòng " + s.line() + " của " + file.getFileName() + " lỗi: "
								+ DbTool.describe(e) + "\n    " + abbreviate(s.sql()), e);
					}
				}
			}
			info("Đã chạy xong, " + number(rows) + " dòng được thêm/sửa (" + seconds(System.nanoTime() - started) + " s).");
			Map<String, TargetTable> tables = target.tables(config.flyway().tableLowerCase());
			target.resetIdentities(tables)
					.forEach((column, next) -> info("Bộ đếm identity " + column + ": giá trị kế tiếp " + number(next)));
			connection.commit();
			markCommitted(SAMPLE_VERSION);
			info("Đã ghi (COMMIT).");

			step(4, "Migrate CSDL đích lên bản mới nhất");
			connection.setAutoCommit(true);
			String finalVersion = migrate(flyway(targetConnect, null));

			out.println();
			out.println("Số dòng từng bảng sau khi migrate:");
			List<List<String>> rowsOut = new ArrayList<>();
			long total = 0;
			for (TargetTable table : target.tables(config.flyway().tableLowerCase()).values()) {
				long count = target.count(table.name());
				total += count;
				rowsOut.add(List.of(table.name(), number(count)));
			}
			rowsOut.add(List.of("Tổng (" + rowsOut.size() + " bảng)", number(total)));
			printTable(List.of("Bảng", "Số dòng"), rowsOut, new boolean[] { false, true });
			printWarnings();
			out.println();
			out.println("XONG: CSDL đích ở V" + finalVersion + ", đã nạp dữ liệu mẫu.");
		}
	}

	private static List<SqlScript.Statement> read(Path file) throws IOException {
		if (!Files.isRegularFile(file)) {
			throw new DbToolException("Không thấy file " + file + ".");
		}
		String text = Files.readString(file, StandardCharsets.UTF_8);
		if (text.startsWith("﻿")) {
			text = text.substring(1);
		}
		List<SqlScript.Statement> statements = SqlScript.split(text);
		if (statements.isEmpty()) {
			throw new DbToolException("File " + file + " không có câu lệnh SQL nào.");
		}
		for (SqlScript.Statement s : statements) {
			if (SqlScript.TRANSACTION_CONTROL.contains(s.firstWord())) {
				throw new DbToolException("File có lệnh " + s.firstWord() + " ở dòng " + s.line()
						+ ": lệnh tự chạy cả file trong một giao dịch, hãy bỏ các lệnh BEGIN/COMMIT/ROLLBACK khỏi file.");
			}
		}
		return statements;
	}

	private static String abbreviate(String sql) {
		String oneLine = sql.replaceAll("\\s+", " ");
		return oneLine.length() <= 200 ? oneLine : oneLine.substring(0, 200) + "...";
	}
}
