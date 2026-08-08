package com.omegabook.server.dbtool;

import java.sql.Array;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.TreeMap;

import com.omegabook.server.dbtool.Schema.ForeignKey;
import com.omegabook.server.dbtool.Schema.TargetColumn;
import com.omegabook.server.dbtool.Schema.TargetTable;

/**
 * CSDL PostgreSQL đích. Bảng nằm trong schema hiện hành của kết nối ({@code current_schema()}, thường là
 * {@code public}), đúng nơi Flyway của server tạo bảng.
 * <p>
 * Câu lệnh sinh ra đặt tên bảng/cột trong ngoặc kép, nhưng tên lấy nguyên văn từ catalog (đã là chữ thường), nên chỉ
 * để tên trùng từ khoá vẫn đúng chứ không tạo tên phân biệt hoa thường.
 */
final class TargetDatabase implements AutoCloseable {

	private final Connection connection;

	private TargetDatabase(Connection connection) {
		this.connection = connection;
	}

	static TargetDatabase open(ToolConfig.Connect connect) {
		Properties props = new Properties();
		if (connect.user() != null) {
			props.setProperty("user", connect.user());
		}
		if (connect.password() != null) {
			props.setProperty("password", connect.password());
		}
		props.setProperty("ApplicationName", "omega-book db-tool");
		// Gộp lô INSERT thành câu nhiều dòng: chép nhanh hơn nhiều lần.
		props.setProperty("reWriteBatchedInserts", "true");
		try {
			return new TargetDatabase(DriverManager.getConnection(connect.url(), props));
		} catch (SQLException e) {
			throw new DbToolException("Không kết nối được CSDL PostgreSQL đích " + connect + ": " + e.getMessage(), e);
		}
	}

	Connection connection() {
		return connection;
	}

	/** Ví dụ: "CSDL omegabook, schema public, PostgreSQL 18.1". */
	String describe() throws SQLException {
		try (Statement st = connection.createStatement(); ResultSet rs = st.executeQuery(
				"select current_database(), current_schema(), current_setting('server_version')")) {
			rs.next();
			return "CSDL " + rs.getString(1) + ", schema " + rs.getString(2) + ", PostgreSQL " + rs.getString(3);
		}
	}

	/**
	 * Bảng, view, sequence, hàm... đã có trong CSDL (ngoài schema hệ thống và đối tượng của extension, ví dụ hàm của
	 * {@code unaccent} do quản trị CSDL tạo sẵn).
	 *
	 * @return tối đa {@code limit} tên dạng schema.tên (hàm có thêm "()")
	 */
	List<String> existingObjects(int limit) throws SQLException {
		List<String> names = new ArrayList<>();
		try (PreparedStatement ps = connection.prepareStatement("""
				select name from (
				  select n.nspname || '.' || c.relname as name
				  from pg_class c join pg_namespace n on n.oid = c.relnamespace
				  where c.relkind in ('r', 'p', 'v', 'm', 'f', 'S')
				    and n.nspname not in ('pg_catalog', 'information_schema')
				    and n.nspname not like 'pg\\_toast%' and n.nspname not like 'pg\\_temp%'
				    and not exists (select 1 from pg_depend d where d.classid = 'pg_class'::regclass
				                    and d.objid = c.oid and d.deptype = 'e')
				  union all
				  select n.nspname || '.' || p.proname || '()'
				  from pg_proc p join pg_namespace n on n.oid = p.pronamespace
				  where n.nspname not in ('pg_catalog', 'information_schema')
				    and n.nspname not like 'pg\\_toast%' and n.nspname not like 'pg\\_temp%'
				    and not exists (select 1 from pg_depend d where d.classid = 'pg_proc'::regclass
				                    and d.objid = p.oid and d.deptype = 'e')
				) o
				order by 1 limit ?""")) {
			ps.setInt(1, limit);
			try (ResultSet rs = ps.executeQuery()) {
				while (rs.next()) {
					names.add(rs.getString(1));
				}
			}
		}
		return names;
	}

	/** Bảng thường của schema hiện hành (trừ bảng lịch sử Flyway), theo tên; cột theo thứ tự khai báo. */
	Map<String, TargetTable> tables(String historyTable) throws SQLException {
		Map<String, List<TargetColumn>> columns = new TreeMap<>();
		try (PreparedStatement ps = connection.prepareStatement("""
				select c.relname, a.attname, format_type(a.atttypid, a.atttypmod), t.typname,
				       a.attidentity <> '', a.attgenerated <> ''
				from pg_class c
				join pg_namespace n on n.oid = c.relnamespace
				join pg_attribute a on a.attrelid = c.oid and a.attnum > 0 and not a.attisdropped
				join pg_type t on t.oid = a.atttypid
				where n.nspname = current_schema() and c.relkind in ('r', 'p') and c.relname <> ?
				order by c.relname, a.attnum""")) {
			ps.setString(1, historyTable);
			try (ResultSet rs = ps.executeQuery()) {
				while (rs.next()) {
					columns.computeIfAbsent(rs.getString(1), k -> new ArrayList<>()).add(new TargetColumn(rs.getString(2),
							rs.getString(3), rs.getString(4), rs.getBoolean(5), rs.getBoolean(6)));
				}
			}
		}
		Map<String, TargetTable> tables = new LinkedHashMap<>();
		columns.forEach((name, cols) -> tables.put(name, new TargetTable(name, List.copyOf(cols))));
		return tables;
	}

	List<ForeignKey> foreignKeys() throws SQLException {
		List<ForeignKey> keys = new ArrayList<>();
		try (Statement st = connection.createStatement(); ResultSet rs = st.executeQuery("""
				select con.conname, child.relname, parent.relname,
				       array(select a.attname from unnest(con.conkey) with ordinality k(attnum, ord)
				             join pg_attribute a on a.attrelid = con.conrelid and a.attnum = k.attnum order by k.ord),
				       array(select a.attname from unnest(con.confkey) with ordinality k(attnum, ord)
				             join pg_attribute a on a.attrelid = con.confrelid and a.attnum = k.attnum order by k.ord)
				from pg_constraint con
				join pg_class child on child.oid = con.conrelid
				join pg_class parent on parent.oid = con.confrelid
				where con.contype = 'f' and con.connamespace = current_schema()::regnamespace
				  and parent.relnamespace = con.connamespace
				order by 2, 1""")) {
			while (rs.next()) {
				keys.add(new ForeignKey(rs.getString(1), rs.getString(2), strings(rs.getArray(4)), rs.getString(3),
						strings(rs.getArray(5))));
			}
		}
		return keys;
	}

	/** Cột thuộc khoá chính của từng bảng. */
	Map<String, Set<String>> primaryKeyColumns() throws SQLException {
		Map<String, Set<String>> result = new TreeMap<>();
		try (Statement st = connection.createStatement(); ResultSet rs = st.executeQuery("""
				select c.relname, a.attname
				from pg_constraint con
				join pg_class c on c.oid = con.conrelid
				join pg_attribute a on a.attrelid = con.conrelid and a.attnum = any (con.conkey)
				where con.contype = 'p' and con.connamespace = current_schema()::regnamespace""")) {
			while (rs.next()) {
				result.computeIfAbsent(rs.getString(1), k -> new HashSet<>()).add(rs.getString(2));
			}
		}
		return result;
	}

	long count(String table) throws SQLException {
		try (Statement st = connection.createStatement();
				ResultSet rs = st.executeQuery("select count(*) from " + quote(table))) {
			rs.next();
			return rs.getLong(1);
		}
	}

	long deleteAll(String table) throws SQLException {
		try (Statement st = connection.createStatement()) {
			return st.executeLargeUpdate("delete from " + quote(table));
		}
	}

	/**
	 * Đặt bộ đếm của mọi cột identity về max(cột) + 1 (bảng trống: 1), để dòng mới sau khi chép/nạp không trùng mã đã
	 * có (giá trị chèn tường minh không làm bộ đếm tăng).
	 *
	 * @return "bảng.cột" -> giá trị kế tiếp
	 */
	Map<String, Long> resetIdentities(Map<String, TargetTable> tables) throws SQLException {
		Map<String, Long> next = new LinkedHashMap<>();
		for (TargetTable table : tables.values()) {
			for (TargetColumn column : table.columns()) {
				if (!column.identity()) {
					continue;
				}
				String sql = "select setval(pg_get_serial_sequence(?, ?), coalesce(max(" + quote(column.name())
						+ "), 0) + 1, false) from " + quote(table.name());
				try (PreparedStatement ps = connection.prepareStatement(sql)) {
					ps.setString(1, quote(table.name()));
					ps.setString(2, column.name());
					try (ResultSet rs = ps.executeQuery()) {
						rs.next();
						next.put(table.name() + "." + column.name(), rs.getLong(1));
					}
				}
			}
		}
		return next;
	}

	static String quote(String name) {
		return "\"" + name.replace("\"", "\"\"") + "\"";
	}

	private static List<String> strings(Array array) throws SQLException {
		return Arrays.asList((String[]) array.getArray());
	}

	@Override
	public void close() throws SQLException {
		try {
			if (!connection.isClosed() && !connection.getAutoCommit()) {
				connection.rollback();
			}
		} finally {
			connection.close();
		}
	}
}
