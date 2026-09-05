package com.omegabook.server.documents;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Component;

import com.omegabook.common.dto.export.ExportColumn;
import com.omegabook.common.dto.export.ExportFormat;
import com.omegabook.common.dto.export.ReportExportRequest;
import com.omegabook.common.dto.export.TableExportRequest;
import com.omegabook.documents.ExcelTable;
import com.omegabook.documents.ReportExcel;
import com.omegabook.server.common.FieldErrors;

/**
 * Đổi dữ liệu web gửi lên (JSON: chuỗi, số, true/false, null) thành bảng Excel của {@code omega-book-documents}: ngày
 * gửi dạng chuỗi ISO thành ô ngày thật theo định dạng của cột, chuỗi quá dài bị cắt ở giới hạn của Excel. Có giới hạn
 * số ô để một yêu cầu không làm đầy bộ nhớ máy chủ.
 */
@Component
class ExportWorkbooks {

	/** Tối đa số ô của một file (khoảng 10.000 dòng × 20 cột). */
	static final int MAX_CELLS = 200_000;
	/** Giới hạn độ dài một ô của Excel. */
	static final int MAX_TEXT = 32_767;

	private final ZoneId zone;

	ExportWorkbooks(Clock clock) {
		this.zone = clock.getZone();
	}

	ExcelTable table(TableExportRequest request) {
		List<ExportColumn> columns = request.columns();
		checkCells(cells(request.rows()), "rows");
		List<List<Object>> rows = new ArrayList<>(request.rows().size());
		int index = 0;
		for (List<Object> row : request.rows()) {
			checkRow(row, columns.size(), "rows[" + index + "]");
			List<Object> values = new ArrayList<>(row.size());
			for (int i = 0; i < row.size(); i++) {
				Object raw = row.get(i) instanceof Map<?, ?> map ? map.get("value") : row.get(i);
				values.add(value(raw, columns.get(i).formatOrText()));
			}
			rows.add(values);
			index++;
		}
		return new ExcelTable(request.title().strip(), columns.stream().map(ExportColumn::name).toList(), rows);
	}

	ReportExcel report(ReportExportRequest request) {
		long total = 0;
		for (ReportExportRequest.Sheet sheet : request.sheets()) {
			for (ReportExportRequest.Table table : sheet.tables()) {
				total += cells(table.rows());
			}
		}
		checkCells(total, "sheets");
		List<ReportExcel.SheetData> sheets = new ArrayList<>();
		for (int s = 0; s < request.sheets().size(); s++) {
			ReportExportRequest.Sheet sheet = request.sheets().get(s);
			List<ReportExcel.Table> tables = new ArrayList<>();
			for (int t = 0; t < sheet.tables().size(); t++) {
				ReportExportRequest.Table table = sheet.tables().get(t);
				String path = "sheets[" + s + "].tables[" + t + "]";
				List<ReportExcel.Column> columns = table.columns().stream()
						.map(c -> new ReportExcel.Column(c.name(), format(c.formatOrText()))).toList();
				List<List<Object>> rows = new ArrayList<>(table.rows().size());
				for (int r = 0; r < table.rows().size(); r++) {
					List<Object> row = table.rows().get(r);
					checkRow(row, columns.size(), path + ".rows[" + r + "]");
					List<Object> values = new ArrayList<>(row.size());
					for (int i = 0; i < row.size(); i++) {
						values.add(cell(row.get(i), table.columns().get(i).formatOrText()));
					}
					rows.add(values);
				}
				tables.add(new ReportExcel.Table(table.caption(), columns, rows, table.lastRowIsTotal()));
			}
			sheets.add(new ReportExcel.SheetData(sheet.name(), tables));
		}
		List<String> filters = request.filterLines() == null ? List.of() : request.filterLines();
		return new ReportExcel(request.title().strip(), filters, sheets);
	}

	/** Một ô của báo cáo: giá trị, hoặc {@code {"value": ..., "format": ...}} có cách ghi riêng. */
	private Object cell(Object raw, ExportFormat columnFormat) {
		if (raw instanceof Map<?, ?> map) {
			ExportFormat own = columnFormat;
			Object format = map.get("format");
			if (format != null) {
				try {
					own = ExportFormat.valueOf(format.toString());
				} catch (IllegalArgumentException e) {
					throw FieldErrors.invalid("format", "Cách ghi ô không hợp lệ: " + format);
				}
			}
			Object value = value(map.get("value"), own);
			return own == columnFormat ? value : new ReportExcel.Formatted(value, format(own));
		}
		return value(raw, columnFormat);
	}

	private Object value(Object raw, ExportFormat format) {
		if (raw == null) {
			return null;
		}
		if (raw instanceof Map<?, ?> || raw instanceof List<?>) {
			throw FieldErrors.invalid("rows", "Mỗi ô chỉ chứa chữ, số, đúng/sai hoặc để trống");
		}
		if (raw instanceof String text) {
			return switch (format) {
			case DATE -> date(text);
			case DATE_TIME -> dateTime(text);
			case INTEGER, MONEY, PERCENT, DECIMAL -> number(text);
			case TEXT -> shorten(text);
			};
		}
		return raw instanceof Number || raw instanceof Boolean ? raw : shorten(raw.toString());
	}

	private static Object date(String text) {
		try {
			return LocalDate.parse(text.length() > 10 ? text.substring(0, 10) : text);
		} catch (DateTimeParseException e) {
			return shorten(text);
		}
	}

	private Object dateTime(String text) {
		try {
			return LocalDateTime.parse(text);
		} catch (DateTimeParseException e) {
			try {
				return OffsetDateTime.parse(text).atZoneSameInstant(zone).toLocalDateTime();
			} catch (DateTimeParseException ignored) {
				return shorten(text);
			}
		}
	}

	private static Object number(String text) {
		try {
			return new BigDecimal(text.strip()).doubleValue();
		} catch (NumberFormatException e) {
			return shorten(text);
		}
	}

	private static String shorten(String text) {
		return text.length() > MAX_TEXT ? text.substring(0, MAX_TEXT) : text;
	}

	private static ReportExcel.Format format(ExportFormat format) {
		return ReportExcel.Format.valueOf(format.name());
	}

	private static long cells(List<List<Object>> rows) {
		long total = 0;
		for (List<Object> row : rows) {
			total += row == null ? 0 : row.size();
		}
		return total;
	}

	private static void checkCells(long total, String field) {
		if (total > MAX_CELLS) {
			throw FieldErrors.invalid(field, "File quá lớn: tối đa " + MAX_CELLS + " ô mỗi lần xuất, hãy lọc bớt dữ liệu");
		}
	}

	private static void checkRow(List<Object> row, int columns, String field) {
		if (row == null || row.size() != columns) {
			throw FieldErrors.invalid(field, "Mỗi dòng phải có " + columns + " giá trị");
		}
	}
}
