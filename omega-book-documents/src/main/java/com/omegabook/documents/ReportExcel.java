package com.omegabook.documents;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.DataFormat;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.ss.util.WorkbookUtil;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

/**
 * File Excel của một báo cáo thống kê: mỗi trang tính ghi tiêu đề, bộ lọc (cửa hàng, kỳ, so sánh), thời điểm xuất,
 * người xuất, rồi tới một hoặc nhiều bảng.
 * <p>
 * Số được ghi thành ô số (cộng được trong Excel) với định dạng theo cột: tiền giữ nguyên giá trị chưa làm tròn, chỉ
 * hiển thị tới đồng; phần trăm là số đã nhân 100 (12,5 nghĩa là 12,5%). Ô {@code null} để trống.
 *
 * @param title       tiêu đề, in ở dòng đầu mỗi trang tính
 * @param filterLines các dòng mô tả bộ lọc, ví dụ "Cửa hàng: Toàn chuỗi"
 * @param sheets      các trang tính
 */
public record ReportExcel(String title, List<String> filterLines, List<SheetData> sheets) {

	/** Cách ghi một cột. */
	public enum Format {
		TEXT, INTEGER, MONEY, PERCENT, DECIMAL, DATE, DATE_TIME
	}

	public record Column(String name, Format format) {
	}

	/** Một ô có cách ghi riêng, khác cách ghi của cột (ví dụ bảng chỉ tiêu có cả tiền, số lượng và phần trăm). */
	public record Formatted(Object value, Format format) {
	}

	/**
	 * Một bảng.
	 *
	 * @param caption        tên bảng in phía trên, {@code null} nếu không cần
	 * @param lastRowIsTotal dòng cuối là dòng tổng (in đậm)
	 */
	public record Table(String caption, List<Column> columns, List<List<Object>> rows, boolean lastRowIsTotal) {

		public Table {
			columns = List.copyOf(columns);
			rows = List.copyOf(rows);
			for (List<Object> row : rows) {
				if (row.size() != columns.size()) {
					throw new IllegalArgumentException("Mỗi dòng phải có " + columns.size() + " giá trị");
				}
			}
		}
	}

	/** Một trang tính: tên (tối đa 31 ký tự, tự bỏ ký tự Excel không cho phép) và các bảng xếp lần lượt. */
	public record SheetData(String name, List<Table> tables) {

		public SheetData {
			tables = List.copyOf(tables);
		}
	}

	private static final DateTimeFormatter EXPORTED_AT = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

	public ReportExcel {
		filterLines = List.copyOf(filterLines);
		sheets = List.copyOf(sheets);
		if (sheets.isEmpty()) {
			throw new IllegalArgumentException("Cần ít nhất một trang tính");
		}
	}

	/** @param exportedBy nhân viên xuất file, {@code null} để bỏ qua */
	public void writeTo(Path file, LocalDateTime exportedAt, String exportedBy) throws IOException {
		try (Workbook workbook = toWorkbook(exportedAt, exportedBy)) {
			ExcelFiles.save(workbook, file);
		}
	}

	/** Ghi file .xlsx vào {@code out} (không đóng {@code out}); máy chủ dùng để trả file cho web. */
	public void writeTo(OutputStream out, LocalDateTime exportedAt, String exportedBy) throws IOException {
		try (Workbook workbook = toWorkbook(exportedAt, exportedBy)) {
			workbook.write(out);
		}
	}

	Workbook toWorkbook(LocalDateTime exportedAt, String exportedBy) {
		Workbook workbook = new XSSFWorkbook();
		Styles styles = new Styles(workbook);
		String exported = "Xuất lúc: " + EXPORTED_AT.format(exportedAt)
				+ (exportedBy == null || exportedBy.isBlank() ? "" : "    Người xuất: " + exportedBy);
		for (SheetData data : sheets) {
			Sheet sheet = workbook.createSheet(uniqueName(workbook, data.name()));
			int width = Math.max(1, data.tables().stream().mapToInt(t -> t.columns().size()).max().orElse(1));
			int rowIndex = 0;
			line(sheet, rowIndex++, title, styles.title, width);
			for (String filter : filterLines) {
				line(sheet, rowIndex++, filter, null, width);
			}
			line(sheet, rowIndex++, exported, null, width);
			for (Table table : data.tables()) {
				rowIndex++;
				rowIndex = writeTable(sheet, rowIndex, table, styles);
			}
			for (int i = 0; i < width; i++) {
				sheet.autoSizeColumn(i);
			}
		}
		return workbook;
	}

	private static String uniqueName(Workbook workbook, String name) {
		String base = WorkbookUtil.createSafeSheetName(name == null || name.isBlank() ? "Dữ liệu" : name);
		String candidate = base;
		for (int i = 2; workbook.getSheet(candidate) != null; i++) {
			String suffix = " (" + i + ")";
			candidate = base.substring(0, Math.min(base.length(), 31 - suffix.length())) + suffix;
		}
		return candidate;
	}

	/** Một dòng chữ trải qua mọi cột của trang (để không làm cột đầu rộng ra khi tự chỉnh độ rộng). */
	private static void line(Sheet sheet, int rowIndex, String text, CellStyle style, int width) {
		Cell cell = sheet.createRow(rowIndex).createCell(0);
		cell.setCellValue(text);
		if (style != null) {
			cell.setCellStyle(style);
		}
		if (width > 1) {
			sheet.addMergedRegion(new CellRangeAddress(rowIndex, rowIndex, 0, width - 1));
		}
	}

	private static int writeTable(Sheet sheet, int rowIndex, Table table, Styles styles) {
		if (table.caption() != null && !table.caption().isBlank()) {
			Cell caption = sheet.createRow(rowIndex++).createCell(0);
			caption.setCellValue(table.caption());
			caption.setCellStyle(styles.caption);
		}
		Row header = sheet.createRow(rowIndex++);
		for (int i = 0; i < table.columns().size(); i++) {
			Cell cell = header.createCell(i);
			cell.setCellValue(table.columns().get(i).name());
			cell.setCellStyle(styles.header);
		}
		for (int r = 0; r < table.rows().size(); r++) {
			boolean total = table.lastRowIsTotal() && r == table.rows().size() - 1;
			List<Object> values = table.rows().get(r);
			Row row = sheet.createRow(rowIndex++);
			for (int i = 0; i < values.size(); i++) {
				Object value = values.get(i);
				Format format = table.columns().get(i).format();
				if (value instanceof Formatted formatted) {
					value = formatted.value();
					format = formatted.format();
				}
				if (value == null) {
					continue;
				}
				Cell cell = row.createCell(i);
				switch (value) {
				case Number number -> cell.setCellValue(number.doubleValue());
				case Boolean bool -> cell.setCellValue(bool);
				case LocalDate date -> cell.setCellValue(date);
				case LocalDateTime dateTime -> cell.setCellValue(dateTime);
				default -> cell.setCellValue(value.toString());
				}
				cell.setCellStyle(styles.of(format, total));
			}
		}
		return rowIndex;
	}

	/** Kiểu ô dùng chung (Excel giới hạn số kiểu trong một file nên không tạo mới cho từng ô). */
	private static final class Styles {

		final CellStyle title;
		final CellStyle caption;
		final CellStyle header;
		private final Map<Format, CellStyle> normal = new EnumMap<>(Format.class);
		private final Map<Format, CellStyle> bold = new EnumMap<>(Format.class);

		Styles(Workbook workbook) {
			Font titleFont = workbook.createFont();
			titleFont.setFontHeightInPoints((short) 16);
			titleFont.setBold(true);
			title = workbook.createCellStyle();
			title.setFont(titleFont);

			Font boldFont = workbook.createFont();
			boldFont.setBold(true);
			caption = workbook.createCellStyle();
			caption.setFont(boldFont);
			header = workbook.createCellStyle();
			header.setFont(boldFont);

			DataFormat formats = workbook.createDataFormat();
			for (Format format : Format.values()) {
				CellStyle plain = workbook.createCellStyle();
				CellStyle strong = workbook.createCellStyle();
				strong.setFont(boldFont);
				String pattern = pattern(format);
				if (pattern != null) {
					plain.setDataFormat(formats.getFormat(pattern));
					strong.setDataFormat(formats.getFormat(pattern));
				}
				normal.put(format, plain);
				bold.put(format, strong);
			}
		}

		CellStyle of(Format format, boolean total) {
			return (total ? bold : normal).get(format);
		}

		private static String pattern(Format format) {
			return switch (format) {
			case INTEGER, MONEY -> "#,##0";
			case PERCENT -> "0.0";
			case DECIMAL -> "#,##0.0#";
			case DATE -> "dd/mm/yyyy";
			case DATE_TIME -> "dd/mm/yyyy hh:mm";
			case TEXT -> null;
			};
		}
	}
}
