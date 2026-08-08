package com.omegabook.server.dbtool;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;

/**
 * Phiên bản schema của CSDL SQL Server nguồn, suy ra từ bảng lịch sử Flyway của nó.
 * <ul>
 * <li>Không có bảng lịch sử nhưng có bảng dữ liệu: CSDL của hệ thống cũ (RMI) chưa từng chạy server mới, tức V1.</li>
 * <li>Có lịch sử: các phiên bản đã chạy thành công phải liền nhau 1..N (dòng BASELINE ở V1 là CSDL cũ được server
 * SQL Server ghi nhận mốc V1). Có dòng chạy lỗi, có lỗ hổng (thiếu một phiên bản ở giữa, tức migration còn treo) hoặc
 * loại dòng lạ thì dừng, vì không biết chắc schema đang ở đâu.</li>
 * </ul>
 * Mô tả của từng phiên bản nguồn phải trùng mô tả migration PostgreSQL cùng số (cùng tên file, ví dụ
 * {@code V4__purchasing_inventory}): migration PostgreSQL V1..V8 tạo đúng schema của bản SQL Server cùng số.
 */
final class SourceVersion {

	/** Phiên bản cuối cùng từng có trên SQL Server; V9 trở đi chỉ có trên PostgreSQL. */
	static final int LAST_SQL_SERVER_VERSION = 8;

	private static final Set<String> VERSIONED_TYPES = Set.of("SQL", "JDBC", "SPRING_JDBC", "BASELINE");

	/** Một dòng của bảng lịch sử Flyway. */
	record HistoryRow(int installedRank, String version, String description, String type, boolean success) {
	}

	private SourceVersion() {
	}

	/**
	 * @return N: phiên bản schema của nguồn
	 * @throws DbToolException khi lịch sử không cho biết chắc phiên bản
	 */
	static int fromHistory(List<HistoryRow> rows) {
		if (rows.isEmpty()) {
			throw new DbToolException("Bảng lịch sử Flyway của CSDL nguồn không có dòng nào: không biết schema đang ở "
					+ "phiên bản nào.");
		}
		List<String> failed = new ArrayList<>();
		for (HistoryRow r : rows) {
			if (!r.success()) {
				failed.add(label(r));
			}
		}
		if (!failed.isEmpty()) {
			throw new DbToolException("Lịch sử Flyway của CSDL nguồn có migration chạy lỗi: " + String.join(", ", failed)
					+ ". Sửa CSDL nguồn trước (chạy lại server SQL Server cho migration hoàn tất, hoặc khôi phục bản sao lưu) "
					+ "rồi mới chuyển.");
		}
		Map<Integer, HistoryRow> byVersion = new TreeMap<>();
		for (HistoryRow r : rows) {
			if ("SCHEMA".equals(r.type())) {
				continue; // Flyway ghi lại việc tự tạo schema, không phải migration
			}
			if (r.version() == null) {
				throw new DbToolException("Lịch sử Flyway của CSDL nguồn có migration lặp lại (repeatable) " + label(r)
						+ ": dự án không dùng loại này, lệnh không chuyển được.");
			}
			if (!VERSIONED_TYPES.contains(r.type())) {
				throw new DbToolException("Lịch sử Flyway của CSDL nguồn có dòng loại " + r.type() + " (" + label(r)
						+ "): lệnh không biết xử lý.");
			}
			int version = parseVersion(r);
			if ("BASELINE".equals(r.type()) && version != 1) {
				throw new DbToolException("CSDL nguồn được ghi mốc (baseline) ở V" + version
						+ " chứ không phải V1: không biết schema trước mốc đó, lệnh không chuyển được.");
			}
			if (byVersion.put(version, r) != null) {
				throw new DbToolException("Lịch sử Flyway của CSDL nguồn ghi V" + version + " hai lần.");
			}
		}
		if (byVersion.isEmpty()) {
			throw new DbToolException("Lịch sử Flyway của CSDL nguồn không có phiên bản nào.");
		}
		int max = ((TreeMap<Integer, HistoryRow>) byVersion).lastKey();
		List<String> missing = new ArrayList<>();
		for (int v = 1; v <= max; v++) {
			if (!byVersion.containsKey(v)) {
				missing.add("V" + v);
			}
		}
		if (!missing.isEmpty()) {
			throw new DbToolException("Lịch sử Flyway của CSDL nguồn thiếu " + String.join(", ", missing) + " (đã chạy tới V"
					+ max + "): migration chạy không theo thứ tự, không biết chắc schema. Lệnh không chuyển được.");
		}
		if (max > LAST_SQL_SERVER_VERSION) {
			throw new DbToolException("CSDL nguồn ở V" + max + " nhưng bản SQL Server chỉ có tới V"
					+ LAST_SQL_SERVER_VERSION + ": đây không phải CSDL SQL Server của dự án.");
		}
		return max;
	}

	/**
	 * Mô tả của các phiên bản nguồn (trừ dòng BASELINE) phải khớp migration PostgreSQL cùng số.
	 *
	 * @param targetDescriptions mô tả migration PostgreSQL theo phiên bản
	 */
	static void checkDescriptions(List<HistoryRow> rows, Map<Integer, String> targetDescriptions) {
		List<String> problems = new ArrayList<>();
		for (HistoryRow r : rows) {
			if (r.version() == null || !VERSIONED_TYPES.contains(r.type()) || "BASELINE".equals(r.type())) {
				continue;
			}
			int version = parseVersion(r);
			String target = targetDescriptions.get(version);
			if (target == null) {
				problems.add("V" + version + " (" + r.description() + ") không có migration PostgreSQL tương ứng");
			} else if (!Objects.equals(target, r.description())) {
				problems.add("V" + version + " nguồn là \"" + r.description() + "\" còn PostgreSQL là \"" + target + "\"");
			}
		}
		if (!problems.isEmpty()) {
			throw new DbToolException("Lịch sử Flyway của CSDL nguồn không khớp migration của server: "
					+ String.join("; ", problems) + ".");
		}
	}

	private static int parseVersion(HistoryRow r) {
		String v = r.version().trim();
		if (!v.matches("\\d{1,9}")) {
			throw new DbToolException("Phiên bản " + v + " trong lịch sử Flyway của CSDL nguồn không phải số nguyên.");
		}
		return Integer.parseInt(v);
	}

	private static String label(HistoryRow r) {
		return (r.version() == null ? "" : "V" + r.version() + " ") + "\"" + r.description() + "\"";
	}
}
