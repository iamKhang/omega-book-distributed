package com.omegabook.client.export;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

import com.omegabook.documents.ExcelFiles;
import com.omegabook.common.voucher.VoucherCodes;

/**
 * File Excel mẫu để nhập mã voucher của đối tác: một cột "Mã", mỗi dòng một mã. Client tạo file mẫu và đọc file
 * người dùng điền, kiểm tra trước (định dạng, trùng trong file) rồi gửi cả danh sách cho server. Server kiểm tra lại
 * và chỉ ghi khi mọi mã đều nhập được (cả file hoặc không gì).
 */
public final class VoucherTemplate {

	/** Tên cột chứa mã. */
	public static final String HEADER = "Mã";
	public static final String SHEET = "Mã voucher";
	/** Số mã tối đa một lần nhập (như server). */
	public static final int MAX_CODES = 10_000;
	/** Số dòng lỗi tối đa liệt kê ra. */
	public static final int MAX_LISTED = 200;

	private static final Pattern SERVER_INDEX = Pattern.compile("codes\\[(\\d+)]");

	private VoucherTemplate() {
	}

	/** Một mã đọc được từ file. */
	public record Line(int excelRow, String code) {
	}

	/**
	 * Kết quả đọc file.
	 *
	 * @param lines    các mã theo thứ tự trong file (đã bỏ dòng trống)
	 * @param problems lỗi theo dòng ("Dòng 5: ..."); có lỗi thì không gửi file lên server
	 */
	public record Parsed(List<Line> lines, List<String> problems) {

		public Parsed {
			lines = List.copyOf(lines);
			problems = List.copyOf(problems);
		}

		public boolean ok() {
			return problems.isEmpty() && !lines.isEmpty();
		}

		/** Các mã để gửi server (giữ nguyên như trong file, server chuẩn hoá). */
		public List<String> codes() {
			return lines.stream().map(Line::code).toList();
		}
	}

	// ---------------------------------------------------------------- file mẫu

	/** Ghi file mẫu (ghi file tạm rồi thay thế). */
	public static void writeTemplate(Path file) throws IOException {
		try (Workbook workbook = template()) {
			ExcelFiles.save(workbook, file);
		}
	}

	static Workbook template() {
		Workbook workbook = new XSSFWorkbook();
		Sheet sheet = workbook.createSheet(SHEET);
		CellStyle text = workbook.createCellStyle();
		text.setDataFormat(workbook.getCreationHelper().createDataFormat().getFormat("@"));
		CellStyle header = workbook.createCellStyle();
		Font bold = workbook.createFont();
		bold.setBold(true);
		header.setFont(bold);
		header.setDataFormat(text.getDataFormat());
		Cell cell = sheet.createRow(0).createCell(0);
		cell.setCellValue(HEADER);
		cell.setCellStyle(header);
		// Cột mã định dạng chữ để Excel không biến "0012" thành 12
		sheet.setDefaultColumnStyle(0, text);
		sheet.setColumnWidth(0, 30 * 256);
		sheet.createFreezePane(0, 1);

		Sheet guide = workbook.createSheet("Hướng dẫn");
		String[] lines = { "Cách điền file nhập mã voucher",
				"- Điền mỗi mã một dòng ở cột \"" + HEADER + "\" của trang \"" + SHEET + "\", bắt đầu từ dòng 2.",
				"- Mã chỉ gồm chữ A-Z và số 0-9, dài từ " + VoucherCodes.MIN_IMPORTED_LENGTH + " đến "
						+ VoucherCodes.MAX_IMPORTED_LENGTH + " kí tự; dấu cách và gạch nối được bỏ qua.",
				"- Mã không được bắt đầu bằng SP và chữ số (dạng mã sản phẩm), không trùng nhau, không trùng mã đã có.",
				"- Mỗi lần nhập tối đa " + String.format(Locale.ROOT, "%,d", MAX_CODES).replace(',', '.') + " mã.",
				"- Có một mã sai thì không mã nào được nhập: sửa hết các dòng báo lỗi rồi nhập lại cả file." };
		for (int i = 0; i < lines.length; i++) {
			guide.createRow(i).createCell(0).setCellValue(lines[i]);
		}
		guide.setColumnWidth(0, 110 * 256);
		workbook.setActiveSheet(0);
		return workbook;
	}

	// ---------------------------------------------------------------- đọc file

	public static Parsed read(Path file) throws IOException {
		try (InputStream in = Files.newInputStream(file)) {
			return read(in);
		}
	}

	/**
	 * Đọc mã ở cột "Mã" (tìm dòng tiêu đề trong 20 dòng đầu của trang đầu tiên, hoặc trang "Mã voucher" nếu có).
	 * Bỏ dòng trống; kiểm tra định dạng, mã trùng trong file và số mã tối đa.
	 */
	public static Parsed read(InputStream in) throws IOException {
		Workbook workbook;
		try {
			workbook = WorkbookFactory.create(in);
		} catch (IOException | RuntimeException e) {
			throw new IOException("Không đọc được file Excel (chỉ nhận file .xlsx, .xls): " + e.getMessage(), e);
		}
		try (workbook) {
			Sheet sheet = workbook.getSheet(SHEET);
			if (sheet == null) {
				sheet = workbook.getSheetAt(0);
			}
			return read(sheet);
		}
	}

	private static Parsed read(Sheet sheet) {
		DataFormatter formatter = new DataFormatter(Locale.ROOT);
		int headerRow = -1;
		int column = -1;
		for (int r = sheet.getFirstRowNum(); r <= Math.min(sheet.getLastRowNum(), 20) && headerRow < 0; r++) {
			Row row = sheet.getRow(r);
			if (row == null) {
				continue;
			}
			for (Cell cell : row) {
				if (HEADER.equalsIgnoreCase(formatter.formatCellValue(cell).strip())) {
					headerRow = r;
					column = cell.getColumnIndex();
					break;
				}
			}
		}
		if (headerRow < 0) {
			return new Parsed(List.of(),
					List.of("Không thấy cột \"" + HEADER + "\": hãy dùng file mẫu (dòng đầu có ô \"" + HEADER + "\")"));
		}
		List<Line> lines = new ArrayList<>();
		for (int r = headerRow + 1; r <= sheet.getLastRowNum(); r++) {
			Row row = sheet.getRow(r);
			Cell cell = row == null ? null : row.getCell(column);
			String value = cell == null ? "" : formatter.formatCellValue(cell).strip();
			if (!value.isEmpty()) {
				lines.add(new Line(r + 1, value));
			}
		}
		return check(lines);
	}

	/** Kiểm tra danh sách mã đã đọc (dùng chung cho file và cho test). */
	static Parsed check(List<Line> lines) {
		List<String> problems = new ArrayList<>();
		if (lines.isEmpty()) {
			problems.add("File không có mã nào (điền mã từ dòng dưới ô \"" + HEADER + "\")");
			return new Parsed(lines, problems);
		}
		if (lines.size() > MAX_CODES) {
			problems.add("File có " + lines.size() + " mã, mỗi lần nhập tối đa " + MAX_CODES
					+ " mã: hãy chia thành nhiều file");
			return new Parsed(lines, problems);
		}
		Map<String, Integer> firstRow = new HashMap<>();
		int errors = 0;
		for (Line line : lines) {
			String problem = VoucherCodes.importProblem(line.code());
			if (problem == null) {
				Integer previous = firstRow.putIfAbsent(VoucherCodes.normalize(line.code()), line.excelRow());
				if (previous != null) {
					problem = "Trùng với mã ở dòng " + previous;
				}
			}
			if (problem != null) {
				errors++;
				if (problems.size() < MAX_LISTED) {
					problems.add("Dòng " + line.excelRow() + " (" + abbreviate(line.code()) + "): " + problem);
				}
			}
		}
		if (errors > MAX_LISTED) {
			problems.add("... và " + (errors - MAX_LISTED) + " dòng lỗi khác");
		}
		return new Parsed(lines, problems);
	}

	/**
	 * Lỗi server trả về theo vị trí ({@code errors["codes[i]"]}, i tính từ 0 trong danh sách đã gửi) đổi thành dòng
	 * trong file. Lỗi không theo vị trí giữ nguyên.
	 */
	public static List<String> serverProblems(Parsed parsed, Map<String, String> errors) {
		List<String> result = new ArrayList<>();
		if (errors == null) {
			return result;
		}
		errors.forEach((key, message) -> {
			Matcher matcher = SERVER_INDEX.matcher(key);
			if (matcher.matches()) {
				int index = Integer.parseInt(matcher.group(1));
				if (index >= 0 && index < parsed.lines().size()) {
					result.add("Dòng " + parsed.lines().get(index).excelRow() + ": " + message);
					return;
				}
			}
			result.add(message);
		});
		return result;
	}

	private static String abbreviate(String text) {
		return text.length() <= 30 ? text : text.substring(0, 30) + "…";
	}
}
