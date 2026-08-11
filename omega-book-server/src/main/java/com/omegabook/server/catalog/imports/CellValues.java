package com.omegabook.server.catalog.imports;

import java.math.BigDecimal;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.regex.Pattern;

import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.DateUtil;
import org.apache.poi.ss.usermodel.FormulaError;
import org.apache.poi.xssf.usermodel.XSSFCell;

import com.omegabook.server.common.Texts;

/**
 * Đổi một ô Excel thành chữ để kiểm tra.
 * <ul>
 * <li>Chuỗi: bỏ khoảng trắng hai đầu, khoảng trắng không ngắt (NBSP) thành dấu cách, bỏ kí tự rộng 0, chuẩn hoá
 * NFC.</li>
 * <li>Số: đọc bằng {@link BigDecimal} để không mất chữ số (ISBN 9786041234567 không thành 9.78604E+12). Ô định dạng
 * phần trăm (5%) đổi lại thành "5%".</li>
 * <li>Công thức: lấy giá trị đã tính sẵn trong file. Công thức {@code DISPIMG} (ảnh trong ô của WPS) là lỗi.</li>
 * <li>Ô lỗi {@code #VALUE!} có thuộc tính {@code vm} là ảnh "đặt trong ô" (Place in Cell) của Excel 365: lỗi kèm
 * hướng dẫn đổi về ảnh nổi.</li>
 * </ul>
 */
final class CellValues {

	/** Excel giữ chính xác tối đa 15 chữ số; số dài hơn đã bị làm tròn khi gõ vào ô kiểu số. */
	static final int MAX_EXACT_DIGITS = 15;

	static final String PLACE_IN_CELL_MESSAGE = "Ảnh \"đặt trong ô\" (Place in Cell) chưa đọc được. Trong Excel, chuột "
			+ "phải vào ảnh, chọn Picture in Cell > Place over Cells (Ảnh trong ô > Đặt trên các ô) để thành ảnh nổi, "
			+ "rồi lưu và tải file lên lại";
	static final String DISPIMG_MESSAGE = "Ảnh chèn bằng hàm DISPIMG của WPS chưa đọc được. Trong WPS, chuột phải "
			+ "vào ảnh, chọn chuyển thành ảnh nổi (Convert to Floating Picture), rồi lưu file .xlsx và tải lên lại";

	private static final Pattern INVISIBLE = Pattern.compile("[\\u200B\\u200C\\u200D\\u2060\\uFEFF]");
	private static final Pattern NO_BREAK_SPACES = Pattern.compile("[\\u00A0\\u2007\\u202F]");
	private static final Pattern DISPIMG = Pattern.compile("(?i)(_xlfn\\.)?DISPIMG\\s*\\(");
	private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");

	/**
	 * Giá trị một ô.
	 *
	 * @param text    chữ đã chuẩn hoá, {@code null} nếu ô trống
	 * @param numeric ô kiểu số (hoặc công thức cho ra số)
	 * @param error   lỗi của ô (không đọc được giá trị), {@code null} nếu không có
	 */
	record CellRead(String text, boolean numeric, String error) {

		static final CellRead BLANK = new CellRead(null, false, null);

		boolean blank() {
			return text == null && error == null;
		}
	}

	private CellValues() {
	}

	/**
	 * @param code cột mã (ISBN, mã vạch): ô số phải là số nguyên không quá 15 chữ số
	 */
	static CellRead read(Cell cell, boolean code) {
		if (cell == null) {
			return CellRead.BLANK;
		}
		CellType type = cell.getCellType();
		if (type == CellType.FORMULA) {
			if (DISPIMG.matcher(formula(cell)).find()) {
				return new CellRead(null, false, DISPIMG_MESSAGE);
			}
			type = cell.getCachedFormulaResultType();
		}
		return switch (type) {
		case STRING -> text(cell.getStringCellValue());
		case NUMERIC -> numeric(cell, code);
		case BOOLEAN -> new CellRead(cell.getBooleanCellValue() ? "TRUE" : "FALSE", false, null);
		case ERROR -> error(cell);
		default -> CellRead.BLANK;
		};
	}

	/** Công thức của ô như trong file (công thức lạ POI không phân tích được thì lấy nguyên văn trong XML). */
	private static String formula(Cell cell) {
		try {
			return cell.getCellFormula();
		} catch (RuntimeException e) {
			if (cell instanceof XSSFCell xssf && xssf.getCTCell().isSetF()) {
				return xssf.getCTCell().getF().getStringValue();
			}
			return "";
		}
	}

	/**
	 * Giá trị số đúng như ghi trong file (thẻ {@code <v>}), không qua {@code double}: mã 13-15 chữ số giữ nguyên
	 * từng chữ số.
	 */
	private static BigDecimal exactNumber(Cell cell, double value) {
		if (cell instanceof XSSFCell xssf && xssf.getCTCell().isSetV()) {
			try {
				return new BigDecimal(xssf.getCTCell().getV().trim());
			} catch (NumberFormatException e) {
				// rơi xuống giá trị double
			}
		}
		return BigDecimal.valueOf(value);
	}

	/** Chuẩn hoá một chuỗi đọc từ ô; rỗng thì {@code null}. */
	static String normalize(String raw) {
		if (raw == null) {
			return null;
		}
		String text = NO_BREAK_SPACES.matcher(INVISIBLE.matcher(raw).replaceAll("")).replaceAll(" ");
		text = Texts.nfc(text).strip();
		return text.isEmpty() ? null : text;
	}

	private static CellRead text(String raw) {
		String text = normalize(raw);
		return text == null ? CellRead.BLANK : new CellRead(text, false, null);
	}

	private static CellRead numeric(Cell cell, boolean code) {
		double value = cell.getNumericCellValue();
		if (Double.isNaN(value) || Double.isInfinite(value)) {
			return new CellRead(null, false, "Ô có giá trị số không hợp lệ");
		}
		if (!code && DateUtil.isCellDateFormatted(cell)) {
			return new CellRead(DATE.format(cell.getLocalDateTimeCellValue()), false, null);
		}
		BigDecimal number = exactNumber(cell, value).stripTrailingZeros();
		if (code) {
			if (number.scale() > 0 || number.signum() < 0) {
				return new CellRead(null, true, "Mã phải là dãy chữ số; hãy định dạng ô là Text rồi gõ lại");
			}
			String digits = number.toPlainString();
			if (digits.length() > MAX_EXACT_DIGITS) {
				return new CellRead(null, true, "Ô kiểu số chỉ giữ đúng 15 chữ số, mã này đã bị Excel làm tròn; hãy "
						+ "định dạng ô là Text rồi gõ lại");
			}
			return new CellRead(digits, true, null);
		}
		String format = cell.getCellStyle() == null ? null : cell.getCellStyle().getDataFormatString();
		if (format != null && format.contains("%")) {
			// Ô phần trăm: Excel lưu 5% là 0,05
			return new CellRead(number.movePointRight(2).stripTrailingZeros().toPlainString() + "%", true, null);
		}
		return new CellRead(number.toPlainString(), true, null);
	}

	private static CellRead error(Cell cell) {
		if (cell instanceof XSSFCell xssf && xssf.getCTCell().isSetVm()) {
			return new CellRead(null, false, PLACE_IN_CELL_MESSAGE);
		}
		String code;
		try {
			code = FormulaError.forInt(cell.getErrorCellValue()).getString();
		} catch (IllegalArgumentException e) {
			code = "#ERROR";
		}
		return new CellRead(null, false, "Ô báo lỗi " + code.toUpperCase(Locale.ROOT) + ", hãy nhập lại giá trị");
	}
}
