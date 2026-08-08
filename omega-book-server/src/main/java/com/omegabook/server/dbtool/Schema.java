package com.omegabook.server.dbtool;

import java.util.List;
import java.util.Locale;

/** Mô tả bảng, cột đọc từ catalog của CSDL nguồn (SQL Server) và đích (PostgreSQL). */
final class Schema {

	private Schema() {
	}

	/** Tên để so khớp: không phân biệt hoa thường (SQL Server giữ "productID", PostgreSQL lưu "productid"). */
	static String key(String name) {
		return name.toLowerCase(Locale.ROOT);
	}

	/** @param dataType kiểu theo INFORMATION_SCHEMA của SQL Server, chữ thường (bit, nvarchar, datetime2...) */
	record SourceColumn(String name, String dataType) {
	}

	record SourceTable(String name, List<SourceColumn> columns) {

		SourceColumn column(String name) {
			return columns.stream().filter(c -> key(c.name()).equals(key(name))).findFirst().orElse(null);
		}
	}

	/**
	 * @param type      kiểu đầy đủ (format_type), để in ra
	 * @param baseType  tên kiểu gốc trong pg_type (bool, int4, varchar, timestamp...)
	 * @param identity  cột identity ({@code GENERATED ... AS IDENTITY}): đặt lại bộ đếm sau khi chép
	 * @param generated cột tính toán ({@code GENERATED ALWAYS AS (...) STORED}): không chèn được, CSDL tự tính
	 */
	record TargetColumn(String name, String type, String baseType, boolean identity, boolean generated) {
	}

	record TargetTable(String name, List<TargetColumn> columns) {

		TargetColumn column(String name) {
			return columns.stream().filter(c -> key(c.name()).equals(key(name))).findFirst().orElse(null);
		}
	}

	/** Khoá ngoại {@code child(childColumns) -> parent(parentColumns)}. */
	record ForeignKey(String name, String child, List<String> childColumns, String parent, List<String> parentColumns) {
	}
}
