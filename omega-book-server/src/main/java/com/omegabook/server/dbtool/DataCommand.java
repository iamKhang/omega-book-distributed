package com.omegabook.server.dbtool;

import java.io.PrintStream;
import java.sql.SQLException;
import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.FlywayException;
import org.flywaydb.core.api.MigrationInfo;
import org.flywaydb.core.api.MigrationVersion;
import org.flywaydb.core.api.output.MigrateOutput;
import org.flywaydb.core.api.output.MigrateResult;

/** Phần dùng chung của hai lệnh dữ liệu: in tiến trình, kiểm tra CSDL đích trống, chạy Flyway, gợi ý khôi phục. */
abstract class DataCommand {

	private static final Locale VI = Locale.forLanguageTag("vi-VN");

	protected final DbToolArgs args;
	protected final ToolConfig config;
	protected final PrintStream out;
	private final List<String> warnings = new ArrayList<>();
	private final int steps;
	private boolean targetChanged;
	private Integer committedAtVersion;

	DataCommand(DbToolArgs args, ToolConfig config, PrintStream out, int steps) {
		this.args = args;
		this.config = config;
		this.out = out;
		this.steps = steps;
	}

	abstract void run() throws Exception;

	/** Cách khôi phục khi lệnh lỗi sau khi đã sửa CSDL đích; {@code null} khi CSDL đích chưa bị đụng tới. */
	String recoveryHint() {
		if (!targetChanged) {
			return null;
		}
		if (committedAtVersion == null) {
			return "CSDL đích đã có bảng do lệnh tạo nhưng KHÔNG có dữ liệu nào được ghi (giao dịch đã huỷ). Xoá CSDL đích, "
					+ "tạo lại CSDL trống (DROP DATABASE ...; CREATE DATABASE ... như README), sửa nguyên nhân rồi chạy lại lệnh.";
		}
		return "Dữ liệu ĐÃ được ghi đầy đủ (CSDL đích đang ở V" + committedAtVersion + "), chỉ bước migrate lên bản mới "
				+ "nhất bị lỗi. Sửa nguyên nhân rồi khởi động server (Flyway tự migrate tiếp), hoặc xoá, tạo lại CSDL "
				+ "đích và chạy lại lệnh.";
	}

	protected void markTargetChanged() {
		targetChanged = true;
	}

	protected void markCommitted(int version) {
		committedAtVersion = version;
	}

	protected void step(int n, String text) {
		out.println();
		out.println("[" + n + "/" + steps + "] " + text);
	}

	protected void info(String text) {
		out.println("    " + text);
	}

	protected void warn(String text) {
		warnings.add(text);
		out.println("    CẢNH BÁO: " + text);
	}

	protected void printWarnings() {
		if (warnings.isEmpty()) {
			return;
		}
		out.println();
		out.println("Cảnh báo (" + warnings.size() + "):");
		warnings.forEach(w -> out.println("  - " + w));
	}

	/** Lệnh chỉ ghi vào CSDL trống: không bảng, view, sequence nào, không lịch sử Flyway. */
	protected void requireEmpty(TargetDatabase target) throws SQLException {
		List<String> existing = target.existingObjects(11);
		if (!existing.isEmpty()) {
			String names = String.join(", ", existing.subList(0, Math.min(10, existing.size())))
					+ (existing.size() > 10 ? ", ..." : "");
			throw new DbToolException("CSDL đích không trống (đã có " + names + "). Lệnh chỉ ghi vào CSDL trống để không "
					+ "trộn lẫn hay ghi đè dữ liệu: tạo một CSDL mới (hoặc xoá đi tạo lại) rồi chạy lại.");
		}
		info("CSDL đích trống.");
	}

	/** Mô tả các migration Flyway tìm thấy, theo phiên bản (chỉ phiên bản là số nguyên). */
	protected static Map<Integer, String> descriptions(Flyway flyway) {
		Map<Integer, String> result = new TreeMap<>();
		for (MigrationInfo m : flyway.info().all()) {
			if (m.getVersion() != null && m.getVersion().getVersion().matches("\\d{1,9}")) {
				result.put(Integer.parseInt(m.getVersion().getVersion()), m.getDescription());
			}
		}
		return result;
	}

	/**
	 * Chạy Flyway, in các migration đã chạy.
	 *
	 * @return phiên bản hiện tại của CSDL đích sau khi chạy
	 */
	protected String migrate(Flyway flyway) {
		MigrateResult result;
		try {
			result = flyway.migrate();
		} catch (FlywayException e) {
			throw new DbToolException("Flyway lỗi khi chạy migration: " + e.getMessage(), e);
		}
		for (MigrateOutput m : result.migrations) {
			info("V" + m.version + " " + m.description + " (" + seconds(m.executionTime * 1_000_000L) + " s)");
		}
		MigrationInfo current = flyway.info().current();
		String version = current == null || current.getVersion() == null ? "?" : current.getVersion().getVersion();
		info("Đã chạy " + result.migrationsExecuted + " migration; CSDL đích ở V" + version + ".");
		return version;
	}

	protected Flyway flyway(ToolConfig.Connect target, MigrationVersion version) {
		var configuration = config.flyway().configure(target.url(), target.user(), target.password());
		if (version != null) {
			configuration.target(version);
		}
		return configuration.load();
	}

	protected void printHeader(String title, String... lines) {
		out.println(title);
		for (String line : lines) {
			info(line);
		}
		info("Thư mục lưu trữ (omega.storage.dir, placeholder storageDir của Flyway): "
				+ (config.storageDir() == null ? "(chưa cấu hình)" : config.storageDir()));
	}

	protected static String number(long n) {
		return NumberFormat.getIntegerInstance(VI).format(n);
	}

	protected static String seconds(long nanos) {
		return String.format(VI, "%.1f", nanos / 1e9);
	}

	/** In bảng nhiều cột, cột số canh phải. */
	protected void printTable(List<String> header, List<List<String>> rows, boolean[] rightAligned) {
		int[] width = new int[header.size()];
		for (int c = 0; c < header.size(); c++) {
			width[c] = header.get(c).length();
			for (List<String> row : rows) {
				width[c] = Math.max(width[c], row.get(c).length());
			}
		}
		List<List<String>> all = new ArrayList<>();
		all.add(header);
		all.addAll(rows);
		for (int r = 0; r < all.size(); r++) {
			StringBuilder line = new StringBuilder("  ");
			for (int c = 0; c < header.size(); c++) {
				String cell = all.get(r).get(c);
				String pad = " ".repeat(width[c] - cell.length());
				line.append(rightAligned[c] ? pad + cell : cell + pad).append(c + 1 < header.size() ? "  " : "");
			}
			out.println(line.toString().stripTrailing());
			if (r == 0) {
				out.println("  " + "-".repeat(line.length() - 2));
			}
		}
	}
}
