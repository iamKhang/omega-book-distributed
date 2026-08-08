package com.omegabook.server.dbtool;

import java.io.FileDescriptor;
import java.io.FileOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.sql.SQLException;
import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

import org.slf4j.LoggerFactory;

/**
 * Lệnh dữ liệu chạy một lần, KHÔNG khởi động Spring (không chạy bộ lập lịch, không gán quản trị lúc khởi động...):
 * chỉ Java thuần, JDBC và Flyway API, nên chạy được trên CSDL trống.
 * <ul>
 * <li>{@code db-transfer}: chép CSDL SQL Server cũ sang CSDL PostgreSQL trống ({@link TransferCommand}).</li>
 * <li>{@code db-load-sample}: nạp dữ liệu mẫu vào CSDL PostgreSQL trống ({@link LoadSampleCommand}).</li>
 * </ul>
 * {@code main} của server chuyển sang đây khi tham số đầu là tên lệnh. Mã thoát: 0 thành công, 1 lỗi, 2 sai cú pháp.
 */
public final class DbTool {

	private DbTool() {
	}

	/** @return {@code true} khi tham số đầu là tên một lệnh dữ liệu */
	public static boolean handles(String[] args) {
		return DbToolArgs.isCommand(args);
	}

	/**
	 * Chạy từ {@code main}: tắt log chi tiết của thư viện (Flyway, driver) rồi chạy lệnh với biến môi trường thật.
	 * Luôn in UTF-8 (tiếng Việt có dấu) dù bảng mã mặc định của terminal là gì: trên Windows chạy {@code chcp 65001}
	 * trước để cửa sổ lệnh hiện đúng; ghi ra file ({@code > ket-qua.txt}) thì file là UTF-8.
	 */
	public static int main(String[] args) {
		quietLogging();
		PrintStream out = new PrintStream(new FileOutputStream(FileDescriptor.out), true, StandardCharsets.UTF_8);
		PrintStream err = new PrintStream(new FileOutputStream(FileDescriptor.err), true, StandardCharsets.UTF_8);
		return run(args, System.getenv(), out, err);
	}

	/**
	 * @param env biến môi trường (test truyền vào được)
	 * @param out tiến trình, tổng kết
	 * @param err thông báo lỗi
	 * @return mã thoát
	 */
	public static int run(String[] args, Map<String, String> env, PrintStream out, PrintStream err) {
		DbToolArgs parsed;
		try {
			parsed = DbToolArgs.parse(args);
		} catch (DbToolException.Usage e) {
			err.println("LỖI: " + e.getMessage());
			err.println();
			err.print(DbToolArgs.USAGE);
			return 2;
		}
		if (parsed.help()) {
			out.print(DbToolArgs.USAGE);
			return 0;
		}
		DataCommand command = null;
		try {
			ToolConfig config = ToolConfig.load(env);
			command = parsed.command() == DbToolArgs.Command.TRANSFER ? new TransferCommand(parsed, config, out)
					: new LoadSampleCommand(parsed, config, out);
			command.run();
			out.flush();
			return 0;
		} catch (DbToolException e) {
			out.flush();
			err.println();
			err.println("LỖI: " + e.getMessage());
		} catch (Exception e) {
			out.flush();
			err.println();
			err.println("LỖI không lường trước: " + describe(e));
			e.printStackTrace(err);
		}
		String hint = command == null ? null : command.recoveryHint();
		if (hint != null) {
			err.println(hint);
		}
		return 1;
	}

	/** Thông báo của lỗi và các nguyên nhân (cả {@link SQLException#getNextException()} của lỗi trong lô), không lặp. */
	static String describe(Throwable error) {
		Set<String> messages = new LinkedHashSet<>();
		Map<Throwable, Boolean> seen = new IdentityHashMap<>();
		for (Throwable t = error; t != null && seen.put(t, Boolean.TRUE) == null; t = t.getCause()) {
			messages.add(t.getMessage() == null ? t.getClass().getSimpleName() : t.getMessage());
			if (t instanceof SQLException sql) {
				for (SQLException next = sql.getNextException(); next != null
						&& seen.put(next, Boolean.TRUE) == null; next = next.getNextException()) {
					messages.add(next.getMessage());
				}
			}
		}
		return String.join(" | ", messages);
	}

	private static void quietLogging() {
		if (LoggerFactory.getLogger(org.slf4j.Logger.ROOT_LOGGER_NAME) instanceof ch.qos.logback.classic.Logger root) {
			root.setLevel(ch.qos.logback.classic.Level.WARN);
		}
	}
}
