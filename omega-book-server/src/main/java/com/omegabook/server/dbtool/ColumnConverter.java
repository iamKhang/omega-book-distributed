package com.omegabook.server.dbtool;

import java.math.BigDecimal;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import com.omegabook.server.dbtool.Schema.SourceColumn;
import com.omegabook.server.dbtool.Schema.TargetColumn;

/**
 * Đọc một cột từ SQL Server và ghi vào cột PostgreSQL tương ứng, theo bảng ánh xạ kiểu của dự án: {@code bit} →
 * {@code boolean}, {@code varbinary}/{@code image} → {@code bytea}, {@code datetime}/{@code datetime2} →
 * {@code timestamp}, {@code nvarchar}/{@code varchar} → {@code varchar}/{@code text}...
 * <ul>
 * <li>Kí tự NUL ({@code \u0000}): SQL Server cho lưu trong chuỗi, PostgreSQL thì không. Kí tự này bị bỏ, có đếm để
 * cảnh báo.</li>
 * <li>Cột khoá (thuộc khoá chính hoặc khoá ngoại, kiểu chữ; cả các cột mã cố ý không có khoá ngoại trong
 * {@link TransferCommand#ID_COLUMNS_WITHOUT_FOREIGN_KEY}): đưa về chữ hoa và bỏ khoảng trắng cuối. SQL Server
 * (collation không phân biệt hoa thường, bỏ qua khoảng trắng cuối khi so sánh) coi "nv01", "NV01 " và "NV01" là một
 * mã, nên khoá ngoại "nv01" trỏ tới "NV01" hợp lệ; PostgreSQL thì không. Chuẩn hoá giống nhau ở bảng cha và bảng con
 * giữ nguyên quan hệ, và khớp với việc server đưa mã người dùng gõ về chữ hoa. Không thể sinh trùng khoá: hai giá trị
 * chỉ khác hoa thường/khoảng trắng cuối vốn đã là trùng khoá trên SQL Server.</li>
 * </ul>
 */
final class ColumnConverter {

	/** Kiểu cột đích (theo pg_type.typname) và kiểu nguồn chuyển được sang nó. */
	enum Kind {
		BOOLEAN(Types.BOOLEAN, Set.of("bit")),
		SMALLINT(Types.SMALLINT, Set.of("tinyint", "smallint")),
		INTEGER(Types.INTEGER, Set.of("tinyint", "smallint", "int")),
		BIGINT(Types.BIGINT, Set.of("tinyint", "smallint", "int", "bigint")),
		NUMERIC(Types.NUMERIC, Set.of("tinyint", "smallint", "int", "bigint", "decimal", "numeric", "money", "smallmoney")),
		DOUBLE(Types.DOUBLE, Set.of("float", "real")),
		REAL(Types.REAL, Set.of("real")),
		TEXT(Types.VARCHAR, Set.of("char", "nchar", "varchar", "nvarchar", "text", "ntext")),
		BYTEA(Types.BINARY, Set.of("binary", "varbinary", "image")),
		TIMESTAMP(Types.TIMESTAMP, Set.of("datetime", "datetime2", "smalldatetime", "date")),
		DATE(Types.DATE, Set.of("date")),
		TIME(Types.TIME, Set.of("time")),
		UUID(Types.OTHER, Set.of("uniqueidentifier"));

		private final int sqlType;
		private final Set<String> sources;

		Kind(int sqlType, Set<String> sources) {
			this.sqlType = sqlType;
			this.sources = sources;
		}
	}

	private static final Map<String, Kind> KINDS = Map.ofEntries(Map.entry("bool", Kind.BOOLEAN),
			Map.entry("int2", Kind.SMALLINT), Map.entry("int4", Kind.INTEGER), Map.entry("int8", Kind.BIGINT),
			Map.entry("numeric", Kind.NUMERIC), Map.entry("float8", Kind.DOUBLE), Map.entry("float4", Kind.REAL),
			Map.entry("varchar", Kind.TEXT), Map.entry("text", Kind.TEXT), Map.entry("bpchar", Kind.TEXT),
			Map.entry("bytea", Kind.BYTEA), Map.entry("timestamp", Kind.TIMESTAMP), Map.entry("date", Kind.DATE),
			Map.entry("time", Kind.TIME), Map.entry("uuid", Kind.UUID));

	private final Kind kind;
	private final String sourceType;
	private final boolean key;
	private long nulStripped;
	private long keysNormalized;

	private ColumnConverter(Kind kind, String sourceType, boolean key) {
		this.kind = kind;
		this.sourceType = sourceType;
		this.key = key;
	}

	/** @return lý do không chuyển được (để liệt kê), hoặc {@code null} khi chuyển được */
	static String incompatibility(SourceColumn source, TargetColumn target) {
		Kind kind = KINDS.get(target.baseType());
		if (kind == null) {
			return "kiểu đích " + target.type() + " chưa được lệnh hỗ trợ";
		}
		if (!kind.sources.contains(source.dataType())) {
			return "không chuyển " + source.dataType() + " sang " + target.type();
		}
		return null;
	}

	/** @param key cột thuộc khoá chính/khoá ngoại: chuẩn hoá mã (chỉ áp dụng cho cột chữ) */
	static ColumnConverter of(SourceColumn source, TargetColumn target, boolean key) {
		String problem = incompatibility(source, target);
		if (problem != null) {
			throw new DbToolException("Cột " + target.name() + ": " + problem + ".");
		}
		Kind kind = KINDS.get(target.baseType());
		return new ColumnConverter(kind, source.dataType(), key && kind == Kind.TEXT);
	}

	Object read(ResultSet rs, int index) throws SQLException {
		Object value = switch (kind) {
			case BOOLEAN -> rs.getBoolean(index);
			case SMALLINT -> rs.getShort(index);
			case INTEGER -> rs.getInt(index);
			case BIGINT -> rs.getLong(index);
			case NUMERIC -> rs.getBigDecimal(index);
			case DOUBLE -> rs.getDouble(index);
			case REAL -> rs.getFloat(index);
			case TEXT -> text(rs.getString(index));
			case BYTEA -> rs.getBytes(index);
			case TIMESTAMP -> "date".equals(sourceType) ? atStartOfDay(rs.getObject(index, LocalDate.class))
					: rs.getObject(index, LocalDateTime.class);
			case DATE -> rs.getObject(index, LocalDate.class);
			case TIME -> rs.getObject(index, LocalTime.class);
			case UUID -> uuid(rs.getString(index));
		};
		return rs.wasNull() ? null : value;
	}

	void bind(PreparedStatement ps, int index, Object value) throws SQLException {
		if (value == null) {
			ps.setNull(index, kind.sqlType);
		} else if (value instanceof byte[] bytes) {
			ps.setBytes(index, bytes);
		} else if (value instanceof String text) {
			ps.setString(index, text);
		} else if (value instanceof BigDecimal decimal) {
			ps.setBigDecimal(index, decimal);
		} else {
			ps.setObject(index, value);
		}
	}

	/** Ước lượng số byte của giá trị, để chia lô theo dung lượng (ảnh sản phẩm có thể lớn). */
	static long weight(Object value) {
		if (value instanceof byte[] bytes) {
			return bytes.length;
		}
		if (value instanceof String text) {
			return 2L * text.length();
		}
		return 16;
	}

	/** Mã khoá theo cách SQL Server coi là bằng nhau: chữ hoa, bỏ khoảng trắng cuối. */
	static String normalizeKey(String value) {
		int end = value.length();
		while (end > 0 && value.charAt(end - 1) == ' ') {
			end--;
		}
		return value.substring(0, end).toUpperCase(Locale.ROOT);
	}

	long nulStripped() {
		return nulStripped;
	}

	long keysNormalized() {
		return keysNormalized;
	}

	private String text(String value) {
		if (value == null) {
			return null;
		}
		if (value.indexOf('\u0000') >= 0) {
			value = value.replace("\u0000", "");
			nulStripped++;
		}
		if (key) {
			String normalized = normalizeKey(value);
			if (!normalized.equals(value)) {
				keysNormalized++;
				value = normalized;
			}
		}
		return value;
	}

	private static LocalDateTime atStartOfDay(LocalDate date) {
		return date == null ? null : date.atStartOfDay();
	}

	private static UUID uuid(String value) {
		return value == null ? null : java.util.UUID.fromString(value);
	}
}
