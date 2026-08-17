package com.omegabook.client.catalog;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.omegabook.client.catalog.ImportPreview.Filter;
import com.omegabook.client.catalog.ImportPreview.RowStatus;
import com.omegabook.common.dto.catalog.ProductImportDto;
import com.omegabook.common.dto.catalog.ProductImportImageDto;
import com.omegabook.common.dto.catalog.ProductImportRowDto;
import com.omegabook.common.enums.ProductImportOutcome;
import com.omegabook.common.enums.ProductImportStatus;
import com.omegabook.common.enums.ProductKind;

class ImportPreviewTest {

	private static ProductImportRowDto row(String sheet, int number, ProductImportOutcome outcome,
			Map<String, List<String>> errors, Map<String, List<String>> warnings, String productId) {
		ProductKind kind = sheet.equals(ImportPreview.BOOK_SHEET) ? ProductKind.BOOK : ProductKind.STATIONERY;
		return new ProductImportRowDto(sheet, number, kind, outcome, "Sản phẩm " + number,
				Map.of("isbn", "9786041234567", "price", "120000"), errors, warnings, productId,
				List.of(new ProductImportImageDto(0, "image/png", 10, 4, 4)));
	}

	private static final ProductImportRowDto OK = row("Sach", 2, ProductImportOutcome.CREATE, Map.of(), Map.of(),
			null);
	private static final ProductImportRowDto WARNING = row("Sach", 3, ProductImportOutcome.CREATE, Map.of(),
			Map.of("row", List.of("Có thể trùng SP11020002")), null);
	private static final ProductImportRowDto SKIPPED = row("Sach", 4, ProductImportOutcome.SKIP, Map.of(), Map.of(),
			"SP11020001");
	private static final ProductImportRowDto ERROR = row("VanPhongPham", 2, ProductImportOutcome.ERROR,
			Map.of("brand", List.of("Không tìm thấy thương hiệu"), "row", List.of("Ảnh dán trong ô")), Map.of(),
			null);

	private static ProductImportDto result(ProductImportStatus status, List<ProductImportRowDto> rows) {
		return new ProductImportDto("NSP151220260001", "a.xlsx", "NV1", "An", status, LocalDateTime.now(), null,
				LocalDateTime.now().plusDays(1), 4, 2, 1, 1, 1, 0, 0, null, rows);
	}

	@Test
	void statusOfEachOutcome() {
		assertEquals(RowStatus.OK, ImportPreview.status(OK));
		assertEquals(RowStatus.WARNING, ImportPreview.status(WARNING));
		assertEquals(RowStatus.SKIPPED, ImportPreview.status(SKIPPED));
		assertEquals(RowStatus.ERROR, ImportPreview.status(ERROR));
		assertEquals("Bỏ qua - Đã có SP11020001", ImportPreview.statusText(SKIPPED));
		assertEquals("Đã thêm SP11010009", ImportPreview.statusText(row("Sach", 5, ProductImportOutcome.CREATED,
				Map.of(), Map.of(), "SP11010009")));
		assertTrue(ImportPreview.status(row("Sach", 6, ProductImportOutcome.FAILED, Map.of(), Map.of(), null))
				.isError());
		// Danh sách cảnh báo rỗng không phải cảnh báo
		assertEquals(RowStatus.OK, ImportPreview.status(row("Sach", 7, ProductImportOutcome.CREATE, Map.of(),
				Map.of("row", List.of()), null)));
	}

	@Test
	void messagesNameTheColumnOfTheSheet() {
		List<String> messages = ImportPreview.messages(ERROR);

		assertTrue(messages.contains("Lỗi - Thương hiệu: Không tìm thấy thương hiệu"), messages.toString());
		assertTrue(messages.contains("Lỗi - Dòng: Ảnh dán trong ô"), messages.toString());
		assertEquals(List.of("Cảnh báo - Dòng: Có thể trùng SP11020002"), ImportPreview.messages(WARNING));
		assertEquals("Mã vạch", ImportPreview.columnName(ProductKind.STATIONERY, "barcode"));
		assertEquals("Giá bìa", ImportPreview.columnName(ProductKind.BOOK, "price"));
		assertEquals("Giá bán", ImportPreview.columnName(ProductKind.STATIONERY, "price"));
		assertEquals("lạ", ImportPreview.columnName(ProductKind.BOOK, "lạ"));
	}

	@Test
	void filtersAndSheets() {
		ProductImportDto result = result(ProductImportStatus.VALIDATED, List.of(OK, WARNING, SKIPPED, ERROR));

		assertEquals(List.of(OK, WARNING, SKIPPED), ImportPreview.rows(result, "Sach", Filter.ALL));
		assertEquals(List.of(OK, WARNING), ImportPreview.rows(result, "Sach", Filter.VALID));
		assertEquals(List.of(WARNING), ImportPreview.rows(result, "Sach", Filter.WARNINGS));
		assertEquals(List.of(SKIPPED), ImportPreview.rows(result, "Sach", Filter.SKIPPED));
		assertEquals(List.of(ERROR), ImportPreview.rows(result, "VanPhongPham", Filter.ERRORS));
		assertEquals(List.of(), ImportPreview.rows(null, "Sach", Filter.ALL));
		assertEquals("Văn phòng phẩm", ImportPreview.sheetTitle("VanPhongPham"));
		assertEquals("9786041234567", ImportPreview.code(OK));
	}

	@Test
	void summaryAndButtons() {
		ProductImportDto validated = result(ProductImportStatus.VALIDATED, List.of());
		assertEquals("4 dòng có dữ liệu: 2 hợp lệ (1 có cảnh báo), 1 lỗi, 1 bỏ qua vì đã có sản phẩm",
				ImportPreview.summary(validated));
		assertTrue(ImportPreview.committable(validated));
		assertTrue(ImportPreview.hasErrors(validated));

		ProductImportDto committed = new ProductImportDto("NSP1", "a.xlsx", "NV1", "An",
				ProductImportStatus.COMMITTED, null, null, null, 4, 2, 1, 0, 0, 1, 1, null, List.of());
		assertEquals("4 dòng có dữ liệu: đã thêm 1 sản phẩm, 1 dòng lỗi khi ghi, 0 dòng lỗi, 1 dòng bỏ qua",
				ImportPreview.summary(committed));
		assertFalse(ImportPreview.committable(committed));
		assertTrue(ImportPreview.hasErrors(committed));
		assertFalse(ImportPreview.committable(null));
	}
}
