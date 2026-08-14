package com.omegabook.client.export;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.omegabook.client.export.VoucherTemplate.Line;
import com.omegabook.client.export.VoucherTemplate.Parsed;

class VoucherTemplateTest {

	@TempDir
	Path dir;

	private static byte[] bytes(Workbook workbook) throws IOException {
		try (workbook; ByteArrayOutputStream out = new ByteArrayOutputStream()) {
			workbook.write(out);
			return out.toByteArray();
		}
	}

	@Test
	void templateRoundTripReadsCodesWithExcelRows() throws IOException {
		Workbook workbook = VoucherTemplate.template();
		Sheet sheet = workbook.getSheet(VoucherTemplate.SHEET);
		int header = -1;
		for (Row row : sheet) {
			if (row.getCell(0) != null && VoucherTemplate.HEADER.equals(row.getCell(0).getStringCellValue())) {
				header = row.getRowNum();
			}
		}
		assertTrue(header >= 0, "File mẫu phải có ô tiêu đề \"Mã\"");
		sheet.createRow(header + 1).createCell(0).setCellValue("sale50");
		sheet.createRow(header + 3).createCell(0).setCellValue(" TET-2026 ");

		Parsed parsed = VoucherTemplate.read(new ByteArrayInputStream(bytes(workbook)));

		assertTrue(parsed.ok(), parsed.problems().toString());
		assertEquals(List.of(new Line(header + 2, "sale50"), new Line(header + 4, "TET-2026")), parsed.lines());
		assertEquals(List.of("sale50", "TET-2026"), parsed.codes());
	}

	@Test
	void writesTemplateFile() throws IOException {
		Path file = dir.resolve("mau.xlsx");
		VoucherTemplate.writeTemplate(file);

		Parsed parsed = VoucherTemplate.read(file);

		assertFalse(parsed.ok());
		assertTrue(parsed.problems().getFirst().startsWith("File không có mã nào"));
	}

	@Test
	void missingHeaderIsReported() throws IOException {
		Workbook workbook = new org.apache.poi.xssf.usermodel.XSSFWorkbook();
		workbook.createSheet("Sheet1").createRow(0).createCell(0).setCellValue("Code");

		Parsed parsed = VoucherTemplate.read(new ByteArrayInputStream(bytes(workbook)));

		assertTrue(parsed.problems().getFirst().startsWith("Không thấy cột \"Mã\""));
	}

	@Test
	void reportsBadFormatAndDuplicates() {
		Parsed parsed = VoucherTemplate.check(List.of(new Line(2, "SALE50"), new Line(3, "SP123"),
				new Line(4, "sale-50"), new Line(5, "AB"), new Line(6, "giảm giá")));

		assertEquals(4, parsed.problems().size(), parsed.problems().toString());
		assertTrue(parsed.problems().get(0).startsWith("Dòng 3 (SP123): "));
		assertEquals("Dòng 4 (sale-50): Trùng với mã ở dòng 2", parsed.problems().get(1));
		assertTrue(parsed.problems().get(2).startsWith("Dòng 5 (AB): Mã phải dài"));
		assertTrue(parsed.problems().get(3).startsWith("Dòng 6 (giảm giá): "));
	}

	@Test
	void limitsCodeCount() {
		List<Line> lines = new ArrayList<>();
		for (int i = 0; i <= VoucherTemplate.MAX_CODES; i++) {
			lines.add(new Line(i + 2, "CODE" + i));
		}

		Parsed parsed = VoucherTemplate.check(lines);

		assertEquals(1, parsed.problems().size());
		assertTrue(parsed.problems().getFirst().contains("tối đa " + VoucherTemplate.MAX_CODES));
	}

	@Test
	void mapsServerIndexesToExcelRows() {
		Parsed parsed = VoucherTemplate.check(List.of(new Line(2, "SALE50"), new Line(7, "TET2026")));
		Map<String, String> errors = new LinkedHashMap<>();
		errors.put("codes[1]", "Mã đã có trong hệ thống");
		errors.put("codes[9]", "Ngoài danh sách");
		errors.put("codes", "Danh sách mã trống");

		assertEquals(List.of("Dòng 7: Mã đã có trong hệ thống", "Ngoài danh sách", "Danh sách mã trống"),
				VoucherTemplate.serverProblems(parsed, errors));
		assertEquals(List.of(), VoucherTemplate.serverProblems(parsed, null));
	}
}
