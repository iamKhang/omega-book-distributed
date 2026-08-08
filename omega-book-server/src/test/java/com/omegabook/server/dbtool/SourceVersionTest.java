package com.omegabook.server.dbtool;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.omegabook.server.dbtool.SourceVersion.HistoryRow;

class SourceVersionTest {

	private static final Map<Integer, String> PG = Map.of(1, "baseline", 2, "catalog", 3, "returns", 4,
			"purchasing inventory", 5, "access control", 6, "promotions", 7, "cash sessions", 8, "reports", 9, "search");

	@Test
	void legacyDatabaseBaselinedByTheOldServerThenUpgraded() {
		// Server SQL Server cũ: baseline-on-migrate ghi mốc V1 rồi chạy V2..V8.
		List<HistoryRow> rows = new ArrayList<>();
		rows.add(new HistoryRow(1, "1", "Schema của hệ thống RMI cũ", "BASELINE", true));
		for (int v = 2; v <= 8; v++) {
			rows.add(new HistoryRow(v, String.valueOf(v), PG.get(v), "SQL", true));
		}
		assertThat(SourceVersion.fromHistory(rows)).isEqualTo(8);
		SourceVersion.checkDescriptions(rows, PG); // không lỗi: dòng BASELINE không so mô tả
	}

	@Test
	void databaseCreatedByFlywayFromV1() {
		List<HistoryRow> rows = List.of(new HistoryRow(1, "1", "baseline", "SQL", true),
				new HistoryRow(2, "2", "catalog", "SQL", true), new HistoryRow(3, "3", "returns", "SQL", true));
		assertThat(SourceVersion.fromHistory(rows)).isEqualTo(3);
		SourceVersion.checkDescriptions(rows, PG);
	}

	@Test
	void schemaCreationRowIsIgnored() {
		List<HistoryRow> rows = List.of(new HistoryRow(0, null, "<< Flyway Schema Creation >>", "SCHEMA", true),
				new HistoryRow(1, "1", "baseline", "SQL", true));
		assertThat(SourceVersion.fromHistory(rows)).isEqualTo(1);
	}

	@Test
	void failedMigrationAborts() {
		List<HistoryRow> rows = List.of(new HistoryRow(1, "1", "baseline", "SQL", true),
				new HistoryRow(2, "2", "catalog", "SQL", true), new HistoryRow(3, "3", "returns", "SQL", false));
		assertThatThrownBy(() -> SourceVersion.fromHistory(rows)).isInstanceOf(DbToolException.class)
				.hasMessageContaining("chạy lỗi").hasMessageContaining("V3 \"returns\"");
	}

	@Test
	void gapMeansAMigrationIsStillPending() {
		List<HistoryRow> rows = List.of(new HistoryRow(1, "1", "baseline", "SQL", true),
				new HistoryRow(2, "3", "returns", "SQL", true));
		assertThatThrownBy(() -> SourceVersion.fromHistory(rows)).isInstanceOf(DbToolException.class)
				.hasMessageContaining("thiếu V2");
	}

	@Test
	void versionsAfterTheLastSqlServerVersionAreRejected() {
		List<HistoryRow> rows = new ArrayList<>();
		for (int v = 1; v <= 9; v++) {
			rows.add(new HistoryRow(v, String.valueOf(v), PG.get(v), "SQL", true));
		}
		assertThatThrownBy(() -> SourceVersion.fromHistory(rows)).isInstanceOf(DbToolException.class)
				.hasMessageContaining("V9").hasMessageContaining("V8");
	}

	@Test
	void unexpectedHistoryRowsAreRejected() {
		assertThatThrownBy(() -> SourceVersion.fromHistory(List.of())).isInstanceOf(DbToolException.class)
				.hasMessageContaining("không có dòng nào");
		assertThatThrownBy(() -> SourceVersion.fromHistory(List.of(new HistoryRow(1, "3", "x", "BASELINE", true))))
				.hasMessageContaining("baseline");
		assertThatThrownBy(() -> SourceVersion.fromHistory(List.of(new HistoryRow(1, "1", "baseline", "SQL", true),
				new HistoryRow(2, null, "views", "SQL", true)))).hasMessageContaining("repeatable");
		assertThatThrownBy(() -> SourceVersion.fromHistory(List.of(new HistoryRow(1, "1", "baseline", "SQL", true),
				new HistoryRow(2, "1", "baseline", "SQL", true)))).hasMessageContaining("hai lần");
		assertThatThrownBy(() -> SourceVersion.fromHistory(List.of(new HistoryRow(1, "1.1", "fix", "SQL", true))))
				.hasMessageContaining("không phải số nguyên");
		assertThatThrownBy(() -> SourceVersion.fromHistory(List.of(new HistoryRow(1, "1", "baseline", "UNDO_SQL", true))))
				.hasMessageContaining("UNDO_SQL");
	}

	@Test
	void descriptionsMustMatchThePostgresqlMigrations() {
		List<HistoryRow> rows = List.of(new HistoryRow(1, "1", "baseline", "SQL", true),
				new HistoryRow(2, "2", "danh muc", "SQL", true));
		assertThatThrownBy(() -> SourceVersion.checkDescriptions(rows, PG)).isInstanceOf(DbToolException.class)
				.hasMessageContaining("V2 nguồn là \"danh muc\" còn PostgreSQL là \"catalog\"");
		assertThatThrownBy(() -> SourceVersion.checkDescriptions(List.of(new HistoryRow(1, "1", "baseline", "SQL", true)),
				Map.of(2, "catalog"))).hasMessageContaining("không có migration PostgreSQL tương ứng");
	}
}
