package com.omegabook.server.catalog.imports;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.text.Normalizer;
import java.time.LocalDate;

import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.FormulaError;
import org.apache.poi.xssf.usermodel.XSSFCell;
import org.apache.poi.xssf.usermodel.XSSFCellStyle;
import org.apache.poi.xssf.usermodel.XSSFRow;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.openxmlformats.schemas.spreadsheetml.x2006.main.STCellType;

import com.omegabook.server.catalog.imports.CellValues.CellRead;

class CellValuesTest {

	private XSSFWorkbook workbook;
	private XSSFRow row;
	private int column;

	@BeforeEach
	void setUp() {
		workbook = new XSSFWorkbook();
		row = workbook.createSheet("Sach").createRow(1);
	}

	@AfterEach
	void tearDown() throws Exception {
		workbook.close();
	}

	private XSSFCell cell() {
		return row.createCell(column++);
	}

	/** Ghi ra file rồi đọc lại (giống file người dùng tải lên). */
	private XSSFCell roundTrip(XSSFCell cell) throws Exception {
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		workbook.write(out);
		XSSFWorkbook reread = new XSSFWorkbook(new ByteArrayInputStream(out.toByteArray()));
		return reread.getSheet("Sach").getRow(1).getCell(cell.getColumnIndex());
	}

	@Test
	void textIsTrimmedNormalizedAndCleaned() {
		XSSFCell cell = cell();
		String decomposed = Normalizer.normalize("Tiếng Việt", Normalizer.Form.NFD);
		cell.setCellValue("  " + decomposed + "​ ");

		CellRead read = CellValues.read(cell, false);

		assertThat(read.text()).isEqualTo("Tiếng Việt").isEqualTo(Normalizer.normalize("Tiếng Việt", Normalizer.Form.NFC));
		assertThat(read.numeric()).isFalse();
		assertThat(read.error()).isNull();
	}

	@Test
	void blankAndWhitespaceCellsAreBlank() {
		XSSFCell spaces = cell();
		spaces.setCellValue("    ");
		assertThat(CellValues.read(spaces, false).blank()).isTrue();
		assertThat(CellValues.read(null, false).blank()).isTrue();
		assertThat(CellValues.read(cell(), false).blank()).isTrue();
	}

	@Test
	void numericCodesKeepEveryDigit() throws Exception {
		XSSFCell isbn = cell();
		isbn.setCellValue(9786041234567d);

		CellRead read = CellValues.read(roundTrip(isbn), true);

		assertThat(read.text()).isEqualTo("9786041234567");
		assertThat(read.numeric()).isTrue();
	}

	@Test
	void numericCodesLongerThanFifteenDigitsOrWithDecimalsAreErrors() {
		XSSFCell rounded = cell();
		rounded.setCellValue(12345678901234567d);
		XSSFCell decimal = cell();
		decimal.setCellValue(978604123.5);

		assertThat(CellValues.read(rounded, true).error()).contains("15 chữ số").contains("Text");
		assertThat(CellValues.read(decimal, true).error()).contains("dãy chữ số");
	}

	@Test
	void numbersArePlainAndPercentFormatIsKept() {
		XSSFCell price = cell();
		price.setCellValue(120000);
		XSSFCell vat = cell();
		vat.setCellValue(0.05);
		XSSFCellStyle percent = workbook.createCellStyle();
		percent.setDataFormat(workbook.createDataFormat().getFormat("0%"));
		vat.setCellStyle(percent);

		assertThat(CellValues.read(price, false).text()).isEqualTo("120000");
		assertThat(CellValues.read(vat, false).text()).isEqualTo("5%");
		assertThat(ImportValues.vat(CellValues.read(vat, false).text())).isEqualTo(5);
	}

	@Test
	void datesAreFormattedDayFirst() {
		XSSFCell date = cell();
		date.setCellValue(LocalDate.of(2024, 3, 9));
		XSSFCellStyle style = workbook.createCellStyle();
		style.setDataFormat(workbook.createDataFormat().getFormat("dd/mm/yyyy"));
		date.setCellStyle(style);

		assertThat(CellValues.read(date, false).text()).isEqualTo("09/03/2024");
	}

	@Test
	void formulaUsesCachedValue() throws Exception {
		XSSFCell formula = cell();
		formula.setCellFormula("100000+20000");
		workbook.getCreationHelper().createFormulaEvaluator().evaluateFormulaCell(formula);

		CellRead read = CellValues.read(roundTrip(formula), false);

		assertThat(read.text()).isEqualTo("120000");
		assertThat(read.numeric()).isTrue();
	}

	@Test
	void wpsDispimgFormulaIsAnError() throws Exception {
		XSSFCell cell = cell();
		// WPS lưu ảnh trong ô thành công thức =DISPIMG("ID_...",1); POI không phân tích được hàm này
		cell.getCTCell().addNewF().setStringValue("_xlfn.DISPIMG(\"ID_4D1B2C\",1)");
		cell.getCTCell().setT(STCellType.STR);
		cell.getCTCell().setV("=DISPIMG(\"ID_4D1B2C\",1)");

		CellRead read = CellValues.read(roundTrip(cell), false);

		assertThat(read.error()).isEqualTo(CellValues.DISPIMG_MESSAGE);
		assertThat(read.text()).isNull();
	}

	@Test
	void excelPlaceInCellPictureIsAnErrorWithInstructions() throws Exception {
		XSSFCell cell = cell();
		// Excel 365 "Place in Cell": <c t="e" vm="1"><v>#VALUE!</v></c>
		cell.setCellErrorValue(FormulaError.VALUE);
		cell.getCTCell().setVm(1);

		CellRead read = CellValues.read(roundTrip(cell), false);

		assertThat(read.error()).isEqualTo(CellValues.PLACE_IN_CELL_MESSAGE);
		assertThat(read.error()).contains("Place over Cells");
	}

	@Test
	void ordinaryErrorCellAsksToRetype() {
		XSSFCell cell = cell();
		cell.setCellErrorValue(FormulaError.DIV0);

		assertThat(cell.getCellType()).isEqualTo(CellType.ERROR);
		assertThat(CellValues.read(cell, false).error()).contains("#DIV/0!");
	}

	@Test
	void booleans() {
		XSSFCell cell = cell();
		cell.setCellValue(true);
		assertThat(CellValues.read(cell, false).text()).isEqualTo("TRUE");
	}
}
