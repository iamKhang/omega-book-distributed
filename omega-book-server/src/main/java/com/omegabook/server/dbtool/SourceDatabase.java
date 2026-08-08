package com.omegabook.server.dbtool;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;
import java.util.stream.Collectors;

import com.omegabook.server.dbtool.Schema.SourceColumn;
import com.omegabook.server.dbtool.Schema.SourceTable;
import com.omegabook.server.dbtool.SourceVersion.HistoryRow;

/** CSDL SQL Server nguồn: chỉ đọc. Bảng nằm trong schema mặc định của tài khoản (thường là {@code dbo}). */
final class SourceDatabase implements AutoCloseable {

	/** Hằng {@code SQLServerConnection.TRANSACTION_SNAPSHOT} của mssql-jdbc. */
	private static final int TRANSACTION_SNAPSHOT = 4096;

	private final Connection connection;
	private final String schema;

	private SourceDatabase(Connection connection, String schema) {
		this.connection = connection;
		this.schema = schema;
	}

	static SourceDatabase open(ToolConfig.Connect connect) throws SQLException {
		Properties props = new Properties();
		if (connect.user() != null) {
			props.setProperty("user", connect.user());
		}
		if (connect.password() != null) {
			props.setProperty("password", connect.password());
		}
		props.setProperty("applicationName", "omega-book db-transfer");
		Connection connection;
		try {
			connection = DriverManager.getConnection(connect.url(), props);
		} catch (SQLException e) {
			throw new DbToolException("Không kết nối được CSDL SQL Server nguồn " + connect + ": " + e.getMessage()
					+ " (máy chủ dùng chứng chỉ tự ký thì thêm ;trustServerCertificate=true vào URL)", e);
		}
		try (Statement st = connection.createStatement(); ResultSet rs = st.executeQuery("SELECT SCHEMA_NAME()")) {
			rs.next();
			return new SourceDatabase(connection, rs.getString(1));
		}
	}

	/** Ví dụ: "CSDL OmegaBook2, schema dbo, SQL Server 16.0.4335.5". */
	String describe() throws SQLException {
		try (Statement st = connection.createStatement();
				ResultSet rs = st.executeQuery("SELECT DB_NAME(), CAST(SERVERPROPERTY('ProductVersion') AS nvarchar(50))")) {
			rs.next();
			return "CSDL " + rs.getString(1) + ", schema " + schema + ", SQL Server " + rs.getString(2);
		}
	}

	boolean hasTable(String name) throws SQLException {
		try (PreparedStatement ps = connection.prepareStatement("SELECT COUNT(*) FROM INFORMATION_SCHEMA.TABLES "
				+ "WHERE TABLE_SCHEMA = ? AND TABLE_NAME = ? AND TABLE_TYPE = 'BASE TABLE'")) {
			ps.setString(1, schema);
			ps.setString(2, name);
			try (ResultSet rs = ps.executeQuery()) {
				rs.next();
				return rs.getInt(1) > 0;
			}
		}
	}

	List<HistoryRow> history(String table) throws SQLException {
		List<HistoryRow> rows = new ArrayList<>();
		String sql = "SELECT installed_rank, version, description, type, success FROM " + quote(schema) + "."
				+ quote(table) + " ORDER BY installed_rank";
		try (Statement st = connection.createStatement(); ResultSet rs = st.executeQuery(sql)) {
			while (rs.next()) {
				rows.add(new HistoryRow(rs.getInt(1), rs.getString(2), rs.getString(3), rs.getString(4),
						rs.getBoolean(5)));
			}
		}
		return rows;
	}

	/** Mọi bảng trong schema, theo tên chữ thường; cột theo thứ tự khai báo. */
	Map<String, SourceTable> tables() throws SQLException {
		Map<String, List<SourceColumn>> columns = new LinkedHashMap<>();
		Map<String, String> names = new LinkedHashMap<>();
		try (PreparedStatement ps = connection.prepareStatement("""
				SELECT c.TABLE_NAME, c.COLUMN_NAME, c.DATA_TYPE
				FROM INFORMATION_SCHEMA.COLUMNS c
				JOIN INFORMATION_SCHEMA.TABLES t ON t.TABLE_SCHEMA = c.TABLE_SCHEMA AND t.TABLE_NAME = c.TABLE_NAME
				WHERE t.TABLE_TYPE = 'BASE TABLE' AND c.TABLE_SCHEMA = ?
				ORDER BY c.TABLE_NAME, c.ORDINAL_POSITION""")) {
			ps.setString(1, schema);
			try (ResultSet rs = ps.executeQuery()) {
				while (rs.next()) {
					String table = rs.getString(1);
					names.put(Schema.key(table), table);
					columns.computeIfAbsent(Schema.key(table), k -> new ArrayList<>())
							.add(new SourceColumn(rs.getString(2), rs.getString(3).toLowerCase(Locale.ROOT)));
				}
			}
		}
		return columns.entrySet().stream().collect(Collectors.toMap(Map.Entry::getKey,
				e -> new SourceTable(names.get(e.getKey()), List.copyOf(e.getValue())), (a, b) -> a, LinkedHashMap::new));
	}

	/**
	 * Mở giao dịch đọc nhất quán cho toàn bộ lần chép: số dòng đếm được và dòng đọc ra cùng một thời điểm. Dùng
	 * SNAPSHOT nếu CSDL bật ALLOW_SNAPSHOT_ISOLATION (không chặn ai), nếu không thì SERIALIZABLE (giữ khoá đọc tới hết
	 * lần chép, server cũ ghi vào sẽ phải chờ: nên dừng server cũ trước khi chuyển).
	 *
	 * @return tên mức cô lập đã dùng
	 */
	String beginConsistentRead() throws SQLException {
		boolean snapshot;
		try (Statement st = connection.createStatement(); ResultSet rs = st
				.executeQuery("SELECT snapshot_isolation_state FROM sys.databases WHERE database_id = DB_ID()")) {
			snapshot = rs.next() && rs.getInt(1) == 1;
		}
		connection.setAutoCommit(false);
		connection.setTransactionIsolation(snapshot ? TRANSACTION_SNAPSHOT : Connection.TRANSACTION_SERIALIZABLE);
		return snapshot ? "SNAPSHOT" : "SERIALIZABLE";
	}

	/** Kết thúc giao dịch đọc (chỉ đọc nên huỷ), nhả khoá đọc nếu có. */
	void endRead() throws SQLException {
		if (!connection.getAutoCommit()) {
			connection.rollback();
			connection.setAutoCommit(true);
		}
	}

	long count(SourceTable table) throws SQLException {
		try (Statement st = connection.createStatement();
				ResultSet rs = st.executeQuery("SELECT COUNT_BIG(*) FROM " + qualified(table))) {
			rs.next();
			return rs.getLong(1);
		}
	}

	interface RowHandler {
		void row(ResultSet rs) throws SQLException;
	}

	/** Đọc lần lượt mọi dòng (driver đọc dần theo luồng, không nạp cả bảng vào bộ nhớ). */
	long read(SourceTable table, List<String> columns, RowHandler handler) throws SQLException {
		String sql = "SELECT " + columns.stream().map(SourceDatabase::quote).collect(Collectors.joining(", ")) + " FROM "
				+ qualified(table);
		long rows = 0;
		try (Statement st = connection.createStatement(ResultSet.TYPE_FORWARD_ONLY, ResultSet.CONCUR_READ_ONLY)) {
			st.setFetchSize(500);
			try (ResultSet rs = st.executeQuery(sql)) {
				while (rs.next()) {
					handler.row(rs);
					rows++;
				}
			}
		}
		return rows;
	}

	private String qualified(SourceTable table) {
		return quote(schema) + "." + quote(table.name());
	}

	/** Tên lấy từ catalog, đặt trong [] để tên trùng từ khoá vẫn đúng. */
	static String quote(String name) {
		return "[" + name.replace("]", "]]") + "]";
	}

	@Override
	public void close() throws SQLException {
		try {
			if (!connection.getAutoCommit()) {
				connection.rollback(); // chỉ đọc: kết thúc giao dịch, nhả khoá
			}
		} finally {
			connection.close();
		}
	}
}
