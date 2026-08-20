package com.omegabook.fx.screens.catalog.importer;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.omegabook.client.catalog.ImportPreview.Filter;
import com.omegabook.client.catalog.ImportPreview.RowStatus;
import com.omegabook.common.dto.catalog.ProductImportDto;
import com.omegabook.common.dto.catalog.ProductImportRowDto;
import com.omegabook.common.enums.ProductImportOutcome;
import com.omegabook.common.enums.ProductImportStatus;
import com.omegabook.common.enums.ProductKind;
import com.omegabook.fx.ui.Tone;

/** Chữ và số đếm của trình nhập Excel. */
class ImportRulesTest {

	@TempDir
	Path temp;

	private static ProductImportRowDto row(ProductImportOutcome outcome, Map<String, List<String>> warnings) {
		return new ProductImportRowDto("Sach", 2, ProductKind.BOOK, outcome, "A", Map.of(), Map.of(), warnings, null,
				List.of());
	}

	private static ProductImportDto result(ProductImportStatus status, int valid, int warning, int error, int skipped,
			int created, int failed, List<ProductImportRowDto> rows) {
		return new ProductImportDto("IMP1", "Sach.XLSX", "NV1", "An", status, LocalDateTime.now(), null,
				LocalDateTime.of(2026, 12, 16, 9, 30), rows.size(), valid, skipped, error, warning, created, failed,
				"IMP0", rows);
	}

	@Test
	void countsRowsPerFilter() {
		ProductImportDto result = result(ProductImportStatus.VALIDATED, 2, 1, 1, 1, 0, 0,
				List.of(row(ProductImportOutcome.CREATE, Map.of()),
						row(ProductImportOutcome.CREATE, Map.of("price", List.of("Giá lạ"))),
						row(ProductImportOutcome.ERROR, Map.of()), row(ProductImportOutcome.SKIP, Map.of())));
		Map<Filter, Integer> counts = ImportWizard.counts(result);
		assertEquals(4, counts.get(Filter.ALL));
		assertEquals(2, counts.get(Filter.VALID));
		assertEquals(1, counts.get(Filter.WARNINGS));
		assertEquals(1, counts.get(Filter.ERRORS));
		assertEquals(1, counts.get(Filter.SKIPPED));
		assertEquals("Thêm 2 sản phẩm mới từ file Sach.XLSX?\n1 dòng có cảnh báo (có thể trùng sản phẩm đã có) vẫn "
				+ "được thêm.\nDòng lỗi (1) và dòng bỏ qua (1) không được thêm.", ImportWizard.confirmText(result));
		assertEquals("Sach-loi.xlsx", ImportWizard.errorFileName(result));
		String hint = ImportWizard.hint(result);
		assertTrue(hint.startsWith("Chưa thêm sản phẩm nào. Kết quả kiểm tra giữ tới 16/12/2026 09:30"), hint);
		assertTrue(hint.contains("đúng file này đã được nhập ở lần IMP0"));
	}

	@Test
	void resultTextsAndTones() {
		ProductImportDto done = result(ProductImportStatus.COMMITTED, 2, 0, 1, 0, 1, 1, List.of());
		assertEquals("Đã thêm 1 sản phẩm. 1 dòng lỗi khi ghi (ví dụ ISBN vừa được dùng cho sản phẩm khác). Bấm "
				+ "\"Tải file lỗi\" để lấy các dòng lỗi, sửa rồi tải lên lại.", ImportWizard.resultText(done));
		assertEquals(Tone.DANGER, ImportWizard.tone(RowStatus.FAILED));
		assertEquals(Tone.SUCCESS, ImportWizard.tone(RowStatus.CREATED));
		assertEquals("Đã huỷ", ImportWizard.statusLabel(ProductImportStatus.CANCELLED));
		assertEquals(com.omegabook.client.format.Formats.money(86000.0), ImportWizard.priceText("86000"));
		assertEquals("86.000đ?", ImportWizard.priceText("86.000đ?"), "giá chưa đọc được giữ nguyên");
		assertTrue(ImportWizard.tooLarge("a.xlsx", 60L * 1024 * 1024).startsWith("File a.xlsx nặng 60 MB, tối đa 50 MB."));
	}

	@Test
	void writesFilesAtomically() throws Exception {
		Path file = Files.writeString(temp.resolve("mau.xlsx"), "cũ");
		ImportWizard.write(file, new byte[] { 9, 8, 7 });
		assertArrayEquals(new byte[] { 9, 8, 7 }, Files.readAllBytes(file));
		try (var files = Files.list(temp)) {
			assertEquals(1, files.count(), "không còn file tạm");
		}
	}
}
