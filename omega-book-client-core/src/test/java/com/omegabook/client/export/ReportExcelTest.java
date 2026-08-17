package com.omegabook.client.export;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;

import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.DateUtil;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.omegabook.client.export.ReportExcel.Column;
import com.omegabook.client.export.ReportExcel.Format;
import com.omegabook.client.export.ReportExcel.Formatted;
import com.omegabook.client.export.ReportExcel.SheetData;
import com.omegabook.client.export.ReportExcel.Table;

class ReportExcelTest {

	@TempDir
	Path dir;

	private static String text(Sheet sheet, int row, int column) {
		return sheet.getRow(row).getCell(column).getStringCellValue();
	}

	@Test
	void filtersComeFirstAndNumbersStayNumbers() throws Exception {
		Table periods = new Table("Theo ngày",
				List.of(new Column("Ngày", Format.DATE), new Column("Số hoá đơn", Format.INTEGER),
						new Column("Doanh thu thuần", Format.MONEY), new Column("% lợi nhuận", Format.PERCENT)),
				List.of(Arrays.asList(LocalDate.of(2026, 12, 1), 3, 1234567.4, 12.5),
						Arrays.asList(LocalDate.of(2026, 12, 2), 0, 0.0, null),
						Arrays.asList("Tổng", 3, 1234567.4, 12.5)),
				true);
		Table summary = new Table(null,
				List.of(new Column("Chỉ tiêu", Format.TEXT), new Column("Kỳ này", Format.MONEY)),
				List.of(List.of("Số hoá đơn", new Formatted(3, Format.INTEGER)),
						List.of("Tỉ lệ (%)", new Formatted(45.25, Format.PERCENT))),
				false);
		ReportExcel excel = new ReportExcel("Thống kê doanh thu",
				List.of("Cửa hàng: Tất cả", "Kỳ: 01/12/2026 – 31/12/2026"),
				List.of(new SheetData("Theo thời gian", List.of(periods)),
						new SheetData("Tổng quan / chỉ tiêu", List.of(summary)),
						new SheetData("Tổng quan / chỉ tiêu", List.of(summary))));
		Path file = dir.resolve("doanhthu.xlsx");

		excel.writeTo(file, LocalDateTime.of(2026, 12, 14, 9, 5), "NV1 - Khang");

		try (InputStream in = Files.newInputStream(file); Workbook workbook = new XSSFWorkbook(in)) {
			assertEquals(3, workbook.getNumberOfSheets());
			assertTrue(workbook.getSheetName(1).startsWith("Tổng quan"));
			assertFalse(workbook.getSheetName(1).contains("/"), "Tên trang bỏ ký tự Excel không cho phép");
			assertTrue(workbook.getSheetName(2).endsWith("(2)"), "Tên trang trùng được đánh số");

			Sheet sheet = workbook.getSheetAt(0);
			assertEquals("Thống kê doanh thu", text(sheet, 0, 0));
			assertEquals("Cửa hàng: Tất cả", text(sheet, 1, 0));
			assertEquals("Kỳ: 01/12/2026 – 31/12/2026", text(sheet, 2, 0));
			assertEquals("Xuất lúc: 14/12/2026 09:05    Người xuất: NV1 - Khang", text(sheet, 3, 0));
			assertNull(sheet.getRow(4), "Một dòng trống trước bảng");
			assertEquals("Theo ngày", text(sheet, 5, 0));
			assertEquals("Doanh thu thuần", text(sheet, 6, 2));

			Row first = sheet.getRow(7);
			assertTrue(DateUtil.isCellDateFormatted(first.getCell(0)));
			assertEquals(LocalDate.of(2026, 12, 1), first.getCell(0).getLocalDateTimeCellValue().toLocalDate());
			assertEquals(CellType.NUMERIC, first.getCell(2).getCellType());
			assertEquals(1234567.4, first.getCell(2).getNumericCellValue(), "Không làm tròn số tiền");
			assertEquals("#,##0", first.getCell(2).getCellStyle().getDataFormatString());
			assertNull(sheet.getRow(8).getCell(3), "Ô null để trống");

			Row total = sheet.getRow(9);
			assertEquals("Tổng", total.getCell(0).getStringCellValue());
			assertTrue(workbook.getFontAt(total.getCell(2).getCellStyle().getFontIndex()).getBold());
			assertFalse(workbook.getFontAt(first.getCell(2).getCellStyle().getFontIndex()).getBold());

			Sheet overview = workbook.getSheetAt(1);
			assertEquals("Chỉ tiêu", text(overview, 5, 0), "Bảng không có tiêu đề thì bắt đầu bằng dòng tên cột");
			assertEquals(3, overview.getRow(6).getCell(1).getNumericCellValue());
			assertEquals("#,##0", overview.getRow(6).getCell(1).getCellStyle().getDataFormatString());
			assertEquals("0.0", overview.getRow(7).getCell(1).getCellStyle().getDataFormatString());
		}
	}

	@Test
	void rowsMustMatchColumnsAndSheetsAreRequired() {
		List<Column> columns = List.of(new Column("A", Format.TEXT), new Column("B", Format.MONEY));
		assertThrows(IllegalArgumentException.class,
				() -> new Table(null, columns, List.of(List.of("chỉ một ô")), false));
		assertThrows(IllegalArgumentException.class, () -> new ReportExcel("x", List.of(), List.of()));
	}
}
