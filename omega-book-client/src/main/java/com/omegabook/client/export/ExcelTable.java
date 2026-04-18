package com.omegabook.client.export;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.HorizontalAlignment;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.VerticalAlignment;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

/**
 * Một bảng Excel đơn giản: dòng tiêu đề, dòng ngày in, dòng tên cột rồi tới dữ liệu.
 * <p>
 * Giá trị ô có thể là {@link String}, {@link Number}, {@link Boolean} hoặc {@link LocalDate} (ghi thành ô ngày
 * thật, định dạng dd/MM/yyyy); {@code null} để trống.
 *
 * @param title   tiêu đề in ở dòng đầu
 * @param columns tên các cột
 * @param rows    dữ liệu, mỗi phần tử là một dòng có đúng {@code columns.length} giá trị
 */
public record ExcelTable(String title, List<String> columns, List<List<Object>> rows) {

	/** Dòng chứa tên cột (đánh số từ 0); dữ liệu bắt đầu ngay dòng sau. */
	public static final int HEADER_ROW = 2;
	private static final DateTimeFormatter PRINTED_AT = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

	public ExcelTable {
		columns = List.copyOf(columns);
		rows = List.copyOf(rows);
		for (List<Object> row : rows) {
			if (row.size() != columns.size()) {
				throw new IllegalArgumentException("Mỗi dòng phải có " + columns.size() + " giá trị");
			}
		}
	}

	/**
	 * Ghi ra file .xlsx. Ghi vào file tạm cạnh đích rồi mới thay thế, để lỗi giữa chừng không làm hỏng file
	 * cũ.
	 */
	public void writeTo(Path file, LocalDateTime printedAt) throws IOException {
		writeTo(file, printedAt, null);
	}

	/** @param printedBy nhân viên xuất file (in cạnh ngày in), {@code null} để bỏ qua */
	public void writeTo(Path file, LocalDateTime printedAt, String printedBy) throws IOException {
		Path absolute = file.toAbsolutePath();
		Path temp = Files.createTempFile(absolute.getParent(), ".omega-export-", ".xlsx");
		try {
			try (Workbook workbook = toWorkbook(printedAt, printedBy); OutputStream out = Files.newOutputStream(temp)) {
				workbook.write(out);
			}
			Files.move(temp, absolute, StandardCopyOption.REPLACE_EXISTING);
		} finally {
			Files.deleteIfExists(temp);
		}
	}

	Workbook toWorkbook(LocalDateTime printedAt, String printedBy) {
		Workbook workbook = new XSSFWorkbook();
		Sheet sheet = workbook.createSheet("Dữ liệu");

		CellStyle titleStyle = workbook.createCellStyle();
		Font titleFont = workbook.createFont();
		titleFont.setFontHeightInPoints((short) 18);
		titleFont.setBold(true);
		titleStyle.setFont(titleFont);
		titleStyle.setAlignment(HorizontalAlignment.CENTER);
		titleStyle.setVerticalAlignment(VerticalAlignment.CENTER);

		CellStyle headerStyle = workbook.createCellStyle();
		Font headerFont = workbook.createFont();
		headerFont.setBold(true);
		headerStyle.setFont(headerFont);

		CellStyle dateStyle = workbook.createCellStyle();
		dateStyle.setDataFormat(workbook.getCreationHelper().createDataFormat().getFormat("dd/mm/yyyy"));
		CellStyle dateTimeStyle = workbook.createCellStyle();
		dateTimeStyle.setDataFormat(workbook.getCreationHelper().createDataFormat().getFormat("dd/mm/yyyy hh:mm"));

		Cell titleCell = sheet.createRow(0).createCell(0);
		titleCell.setCellValue(title);
		titleCell.setCellStyle(titleStyle);
		if (columns.size() > 1) {
			sheet.addMergedRegion(new CellRangeAddress(0, 0, 0, columns.size() - 1));
		}
		sheet.createRow(1).createCell(0).setCellValue("Ngày in: " + PRINTED_AT.format(printedAt)
				+ (printedBy == null || printedBy.isBlank() ? "" : "    Nhân viên: " + printedBy));

		Row header = sheet.createRow(HEADER_ROW);
		for (int i = 0; i < columns.size(); i++) {
			Cell cell = header.createCell(i);
			cell.setCellValue(columns.get(i));
			cell.setCellStyle(headerStyle);
		}

		int rowIndex = HEADER_ROW + 1;
		for (List<Object> values : rows) {
			Row row = sheet.createRow(rowIndex++);
			for (int i = 0; i < values.size(); i++) {
				Object value = values.get(i);
				if (value == null) {
					continue;
				}
				Cell cell = row.createCell(i);
				switch (value) {
				case Number number -> cell.setCellValue(number.doubleValue());
				case Boolean bool -> cell.setCellValue(bool);
				case LocalDate date -> {
					cell.setCellValue(date);
					cell.setCellStyle(dateStyle);
				}
				case LocalDateTime dateTime -> {
					cell.setCellValue(dateTime);
					cell.setCellStyle(dateTimeStyle);
				}
				default -> cell.setCellValue(value.toString());
				}
			}
		}
		for (int i = 0; i < columns.size(); i++) {
			sheet.autoSizeColumn(i);
		}
		return workbook;
	}
}
