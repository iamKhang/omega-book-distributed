package com.omegabook.server.dbtool;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.SQLException;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Mã thoát và thông báo của lệnh khi lỗi xảy ra trước khi kết nối CSDL (không cần Docker). */
class DbToolTest {

	/** Cổng 1 không có ai nghe: test nào lỡ kết nối thật sẽ lỗi ngay chứ không treo. */
	private static final Map<String, String> ENV = Map.of("OMEGA_DB_URL", "jdbc:postgresql://127.0.0.1:1/khong-co",
			"OMEGA_DB_USERNAME", "omega", "OMEGA_DB_PASSWORD", "x");

	@TempDir
	Path dir;

	@Test
	void usageErrorPrintsHelpAndExitsWithTwo() {
		Result r = run(ENV, "db-transfer", "--source-password=bi-mat");
		assertThat(r.code).isEqualTo(2);
		assertThat(r.err).contains("LỖI: Không nhận mật khẩu trên dòng lệnh").contains("Cách dùng:");
		assertThat(r.out).isEmpty();
	}

	@Test
	void helpExitsWithZero() {
		Result r = run(ENV, "db-load-sample", "--help");
		assertThat(r.code).isZero();
		assertThat(r.out).contains("db-transfer --source-url=").contains("OMEGA_SOURCE_DB_PASSWORD");
	}

	@Test
	void missingSampleFileStopsBeforeTouchingTheTarget() {
		Result r = run(ENV, "db-load-sample", dir.resolve("khong-co.sql").toString());
		assertThat(r.code).isEqualTo(1);
		assertThat(r.err).contains("Không thấy file");
		// Chưa sửa gì ở đích nên không có gợi ý xoá, tạo lại CSDL.
		assertThat(r.err).doesNotContain("DROP DATABASE");
	}

	@Test
	void sampleFileMustNotManageItsOwnTransaction() throws IOException {
		Path file = dir.resolve("mau.sql");
		Files.writeString(file, "BEGIN;\nINSERT INTO Store (storeID) VALUES ('ST001');\nCOMMIT;\n");
		Result r = run(ENV, "db-load-sample", file.toString());
		assertThat(r.code).isEqualTo(1);
		assertThat(r.err).contains("BEGIN").contains("dòng 1");
	}

	@Test
	void targetMustBePostgresql() {
		Result r = run(Map.of("OMEGA_DB_URL", "jdbc:sqlserver://localhost:1433;databaseName=OmegaBook2"),
				"db-load-sample", "mau.sql");
		assertThat(r.code).isEqualTo(1);
		assertThat(r.err).contains("CSDL đích phải là PostgreSQL");
	}

	@Test
	void sourcePasswordComesFromTheEnvironment() {
		Result r = run(ENV, "db-transfer", "--source-url=jdbc:sqlserver://127.0.0.1:1;databaseName=A",
				"--source-user=sa");
		assertThat(r.code).isEqualTo(1);
		assertThat(r.err).contains("OMEGA_SOURCE_DB_PASSWORD");
	}

	@Test
	void describeListsCausesAndBatchErrorsOnce() {
		SQLException batch = new SQLException("Batch entry 0 insert into bill ... was aborted");
		batch.setNextException(new SQLException("ERROR: insert or update on table \"bill\" violates foreign key"));
		RuntimeException wrapped = new RuntimeException("Ghi bảng Bill lỗi", batch);
		assertThat(DbTool.describe(wrapped)).isEqualTo("Ghi bảng Bill lỗi | Batch entry 0 insert into bill ... was aborted"
				+ " | ERROR: insert or update on table \"bill\" violates foreign key");
	}

	private record Result(int code, String out, String err) {
	}

	private static Result run(Map<String, String> env, String... args) {
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		ByteArrayOutputStream err = new ByteArrayOutputStream();
		int code = DbTool.run(args, env, new PrintStream(out, true, StandardCharsets.UTF_8),
				new PrintStream(err, true, StandardCharsets.UTF_8));
		return new Result(code, out.toString(StandardCharsets.UTF_8), err.toString(StandardCharsets.UTF_8));
	}
}
