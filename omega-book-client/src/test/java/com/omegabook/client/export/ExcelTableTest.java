package com.omegabook.client.export;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.DateUtil;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.omegabook.common.dto.catalog.BookDetails;
import com.omegabook.common.dto.catalog.ProductDto;
import com.omegabook.common.dto.catalog.StationeryDetails;
import com.omegabook.common.enums.BookCategory;
import com.omegabook.common.enums.BookOrigin;
import com.omegabook.common.enums.ProductKind;
import com.omegabook.common.enums.StationeryType;

class ExcelTableTest {

	private static final ProductDto BOOK = new ProductDto("SP11010001", "Dế Mèn", ProductKind.BOOK, 154000, 10, 5,
			5, 100000, false, List.of(), new BookDetails("Tô Hoài", "Kim Đồng", 2020, "Truyện", 120, true, "Tiếng Việt", null,
					BookOrigin.LOCAL, BookCategory.LITERATURE),
			null, null, null);
	private static final ProductDto PEN = new ProductDto("SP20010001", "Bút bi", ProductKind.STATIONERY, 25920, 8, 0,
			0, 16000, true, List.of("3f1c2a90-0000-4000-8000-000000000001"), null,
			new StationeryDetails("Nhiều màu", 10.5, "Nhựa", "Việt Nam", StationeryType.PEN, "TH0001", "Thiên Long"),
			null, null);

	@TempDir
	Path dir;

	private static Workbook read(Path file) throws Exception {
		try (InputStream in = Files.newInputStream(file)) {
			return new XSSFWorkbook(in);
		}
	}

	@Test
	void dataStartsBelowTheHeaderAndKeepsRealDatesAndNumbers() throws Exception {
		Path file = dir.resolve("khach.xlsx");
		new ExcelTable("Danh sách khách hàng", List.of("Mã", "Ngày sinh", "Điểm"),
				List.of(List.of("KH1", LocalDate.of(1992, 2, 3), 1500), List.of("KH2", LocalDate.of(2000, 1, 1), 0)))
				.writeTo(file, LocalDateTime.of(2026, 12, 14, 9, 5), "NV1 - Khang");

		try (Workbook workbook = read(file)) {
			Sheet sheet = workbook.getSheetAt(0);
			assertEquals("Danh sách khách hàng", sheet.getRow(0).getCell(0).getStringCellValue());
			assertEquals("Ngày in: 14/12/2026 09:05    Nhân viên: NV1 - Khang",
					sheet.getRow(1).getCell(0).getStringCellValue());
			Row header = sheet.getRow(ExcelTable.HEADER_ROW);
			assertEquals("Mã", header.getCell(0).getStringCellValue());
			assertEquals("Ngày sinh", header.getCell(1).getStringCellValue());
			Row first = sheet.getRow(ExcelTable.HEADER_ROW + 1);
			assertEquals("KH1", first.getCell(0).getStringCellValue());
			assertEquals(CellType.NUMERIC, first.getCell(1).getCellType());
			assertTrue(DateUtil.isCellDateFormatted(first.getCell(1)));
			assertEquals(LocalDate.of(1992, 2, 3), first.getCell(1).getLocalDateTimeCellValue().toLocalDate());
			assertEquals(1500, first.getCell(2).getNumericCellValue());
			assertEquals(ExcelTable.HEADER_ROW + 2, sheet.getLastRowNum());
		}
	}

	@Test
	void rowsMustMatchColumns() {
		assertThrows(IllegalArgumentException.class,
				() -> new ExcelTable("x", List.of("A", "B"), List.of(List.of("only one"))));
	}

	@Test
	void extensionIsAddedOnlyWhenMissing() {
		assertEquals("a.xlsx", ExcelFiles.withExtension(Path.of("a")).getFileName().toString());
		assertEquals("b.XLSX", ExcelFiles.withExtension(Path.of("b.XLSX")).getFileName().toString());
		assertEquals("c.xlsx", ExcelFiles.withExtension(Path.of("c.xlsx")).getFileName().toString());
	}

	@Test
	void productTablesUseTheirOwnTitlesAndColumns() throws Exception {
		ExcelTable all = ProductExcel.all(List.of(BOOK, PEN));
		assertEquals("Danh sách sản phẩm", all.title());
		assertEquals(List.of("SP11010001", "Dế Mèn", 100000.0, 10.0, 154000.0, 5, "Sách", "Văn học"),
				all.rows().get(0));
		assertEquals("Bút - viết", all.rows().get(1).get(7));
		assertEquals("VAT (%)", all.columns().get(3));

		ExcelTable books = ProductExcel.books(List.of(BOOK, PEN), BookCategory.LITERATURE);
		assertEquals("Danh sách sách - Văn học", books.title());
		assertEquals(1, books.rows().size());
		assertEquals("Bìa cứng", books.rows().get(0).get(11));

		ExcelTable stationery = ProductExcel.stationery(List.of(BOOK, PEN), null);
		assertEquals("Danh sách văn phòng phẩm", stationery.title());
		assertEquals(List.of(1, "SP20010001", "Bút bi", 16000.0, 8.0, 25920.0, 0, "Bút - viết", "Nhiều màu",
				"Việt Nam", 10.5, "Nhựa", "Thiên Long"), stationery.rows().get(0));

		Path file = dir.resolve("sp.xlsx");
		books.writeTo(file, LocalDateTime.now());
		try (Workbook workbook = read(file)) {
			Row row = workbook.getSheetAt(0).getRow(ExcelTable.HEADER_ROW + 1);
			assertEquals("SP11010001", row.getCell(0).getStringCellValue());
			assertEquals(null, row.getCell(9), "Dịch giả trống thì để ô trống");
		}
	}
}
