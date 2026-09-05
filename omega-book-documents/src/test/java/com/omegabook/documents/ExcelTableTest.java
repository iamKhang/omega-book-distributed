package com.omegabook.documents;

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

class ExcelTableTest {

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
}
