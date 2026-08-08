package com.omegabook.server.dbtool;

import java.nio.file.Path;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Tham số dòng lệnh của hai lệnh dữ liệu.
 * <p>
 * Tuỳ chọn viết dạng {@code --ten=gia-tri}. Mật khẩu KHÔNG bao giờ nhận từ dòng lệnh (lộ trong lịch sử lệnh và danh
 * sách tiến trình của máy): mật khẩu nguồn đọc từ biến môi trường {@value ToolConfig#SOURCE_PASSWORD_ENV}, mật khẩu
 * đích từ {@code OMEGA_DB_PASSWORD} như server.
 *
 * @param command    lệnh
 * @param sourceUrl  JDBC URL SQL Server nguồn ({@code db-transfer})
 * @param sourceUser tài khoản SQL Server nguồn ({@code db-transfer}); có thể bỏ khi URL dùng đăng nhập tích hợp
 * @param targetUrl  ghi đè JDBC URL PostgreSQL đích (mặc định như server: {@code OMEGA_DB_URL})
 * @param targetUser ghi đè tài khoản PostgreSQL đích (mặc định như server: {@code OMEGA_DB_USERNAME})
 * @param sampleFile file SQL mẫu cho PostgreSQL ({@code db-load-sample})
 * @param help       chỉ in hướng dẫn
 */
public record DbToolArgs(Command command, String sourceUrl, String sourceUser, String targetUrl, String targetUser,
		Path sampleFile, boolean help) {

	public enum Command {
		TRANSFER("db-transfer", Set.of("source-url", "source-user", "target-url", "target-user"), 0),
		LOAD_SAMPLE("db-load-sample", Set.of("target-url", "target-user"), 1);

		private final String word;
		private final Set<String> options;
		private final int positionals;

		Command(String word, Set<String> options, int positionals) {
			this.word = word;
			this.options = options;
			this.positionals = positionals;
		}

		public String word() {
			return word;
		}

		static Command of(String word) {
			for (Command c : values()) {
				if (c.word.equals(word)) {
					return c;
				}
			}
			return null;
		}
	}

	public static final String USAGE = """
			Cách dùng:
			  java -jar omega-book-server.jar db-transfer --source-url=<jdbc:sqlserver://...> --source-user=<tài khoản> \\
			      [--target-url=<jdbc:postgresql://...>] [--target-user=<tài khoản>]
			      Chép toàn bộ dữ liệu từ CSDL SQL Server cũ sang một CSDL PostgreSQL TRỐNG.
			      Mật khẩu nguồn: biến môi trường OMEGA_SOURCE_DB_PASSWORD.
			  java -jar omega-book-server.jar db-load-sample <file.sql> [--target-url=...] [--target-user=...]
			      Nạp file dữ liệu mẫu (cú pháp PostgreSQL, schema V1) vào một CSDL PostgreSQL TRỐNG.
			  Đích mặc định giống server: OMEGA_DB_URL, OMEGA_DB_USERNAME, OMEGA_DB_PASSWORD;
			  thư mục lưu trữ: OMEGA_STORAGE_DIR (mặc định ./omega-data).
			""";

	/** @return {@code true} khi tham số đầu là tên một lệnh dữ liệu (server không khởi động Spring) */
	public static boolean isCommand(String[] args) {
		return args != null && args.length > 0 && Command.of(args[0]) != null;
	}

	/** @throws DbToolException.Usage khi sai cú pháp */
	public static DbToolArgs parse(String[] args) {
		if (!isCommand(args)) {
			throw new DbToolException.Usage("Tham số đầu phải là db-transfer hoặc db-load-sample.");
		}
		Command command = Command.of(args[0]);
		Map<String, String> options = new LinkedHashMap<>();
		List<String> positionals = new java.util.ArrayList<>();
		boolean help = false;
		for (String arg : Arrays.asList(args).subList(1, args.length)) {
			if (arg.equals("--help") || arg.equals("-h")) {
				help = true;
				continue;
			}
			if (!arg.startsWith("--")) {
				positionals.add(arg);
				continue;
			}
			int eq = arg.indexOf('=');
			String name = (eq < 0 ? arg.substring(2) : arg.substring(2, eq)).toLowerCase(Locale.ROOT);
			if (name.contains("password")) {
				throw new DbToolException.Usage("Không nhận mật khẩu trên dòng lệnh (sẽ lộ trong lịch sử lệnh và danh sách "
						+ "tiến trình). Đặt mật khẩu nguồn vào biến môi trường " + ToolConfig.SOURCE_PASSWORD_ENV
						+ ", mật khẩu đích vào OMEGA_DB_PASSWORD.");
			}
			if (!command.options.contains(name)) {
				throw new DbToolException.Usage("Lệnh " + command.word + " không có tuỳ chọn --" + name + ".");
			}
			if (eq < 0 || eq == arg.length() - 1) {
				throw new DbToolException.Usage("Tuỳ chọn --" + name + " cần giá trị, viết dạng --" + name + "=<giá trị>.");
			}
			if (options.put(name, arg.substring(eq + 1)) != null) {
				throw new DbToolException.Usage("Tuỳ chọn --" + name + " ghi hai lần.");
			}
		}
		if (help) {
			return new DbToolArgs(command, null, null, null, null, null, true);
		}
		if (positionals.size() != command.positionals) {
			throw new DbToolException.Usage(command.positionals == 0
					? "Lệnh " + command.word + " không nhận tham số " + positionals + "; tuỳ chọn viết dạng --ten=gia-tri."
					: "Lệnh " + command.word + " cần đúng một đường dẫn file SQL mẫu.");
		}
		for (String url : new String[] { options.get("source-url"), options.get("target-url") }) {
			if (url != null && url.toLowerCase(Locale.ROOT).contains("password=")) {
				throw new DbToolException.Usage("JDBC URL không được chứa mật khẩu (password=...). Đặt mật khẩu nguồn vào "
						+ ToolConfig.SOURCE_PASSWORD_ENV + ", mật khẩu đích vào OMEGA_DB_PASSWORD.");
			}
		}
		String sourceUrl = options.get("source-url");
		String sourceUser = options.get("source-user");
		if (command == Command.TRANSFER) {
			if (sourceUrl == null) {
				throw new DbToolException.Usage("Thiếu --source-url=<jdbc:sqlserver://...> (CSDL SQL Server nguồn).");
			}
			if (!sourceUrl.startsWith("jdbc:sqlserver:")) {
				throw new DbToolException.Usage("--source-url phải là JDBC URL của SQL Server (bắt đầu bằng jdbc:sqlserver:).");
			}
			if (sourceUser == null && !usesIntegratedLogin(sourceUrl)) {
				throw new DbToolException.Usage("Thiếu --source-user=<tài khoản SQL Server nguồn>.");
			}
		}
		Path sample = command == Command.LOAD_SAMPLE ? Path.of(positionals.get(0)) : null;
		return new DbToolArgs(command, sourceUrl, sourceUser, options.get("target-url"), options.get("target-user"), sample,
				false);
	}

	private static boolean usesIntegratedLogin(String url) {
		String lower = url.toLowerCase(Locale.ROOT).replace(" ", "");
		return lower.contains("integratedsecurity=true") || lower.contains("authentication=");
	}
}
