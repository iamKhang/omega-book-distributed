package com.omegabook.server.catalog.imports;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.ByteArrayInputStream;
import java.util.List;

import org.apache.poi.xssf.usermodel.XSSFRow;
import org.apache.poi.xssf.usermodel.XSSFSheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;

import com.omegabook.common.enums.ProductImportColumn;
import com.omegabook.common.enums.ProductKind;

class ImportHeadersTest {

	private static XSSFSheet sheet(int headerRow, List<String> headers) {
		XSSFWorkbook workbook = new XSSFWorkbook();
		XSSFSheet sheet = workbook.createSheet("Sach");
		if (headerRow > 0) {
			sheet.createRow(0).createCell(0).setCellValue("Danh sách sách nhập tháng 12");
		}
		XSSFRow row = sheet.createRow(headerRow);
		for (int c = 0; c < headers.size(); c++) {
			if (headers.get(c) != null) {
				row.createCell(c).setCellValue(headers.get(c));
			}
		}
		return sheet;
	}

	@Test
	void templateHeadersMapToTheirOwnColumns() throws Exception {
		try (XSSFWorkbook workbook = new XSSFWorkbook(
				new ByteArrayInputStream(ImportTemplates.template(ImportTestFiles.BRANDS)))) {
			for (ProductKind kind : ProductKind.values()) {
				ImportHeaders.Layout layout = ImportHeaders.locate(
						workbook.getSheet(ImportWorkbookReader.sheetName(kind)), kind);
				assertThat(layout.headerRow()).isZero();
				List<ProductImportColumn> columns = ProductImportColumn.of(kind);
				for (int c = 0; c < columns.size(); c++) {
					assertThat(layout.column(columns.get(c))).as(columns.get(c).name()).isEqualTo(c);
				}
			}
		}
	}

	@Test
	void columnsAreFoundByHeaderTextInAnyOrderCaseAndAccent() {
		// Người dùng tự làm bảng: dòng tiêu đề thứ 3, cột đổi chỗ, viết hoa, bỏ dấu, tên gọi khác, thêm cột riêng
		XSSFSheet sheet = sheet(2, java.util.Arrays.asList("Ghi chú", "GIÁ BÌA *", "ten sach", "Tác giả",
				"Nha xuat ban", "nam xb", "  Số   trang ", "Ngôn ngữ", "Nguồn gốc", "Thể loại", "VAT", "Mã ISBN",
				null, "Hình ảnh", "Lỗi"));

		ImportHeaders.Layout layout = ImportHeaders.locate(sheet, ProductKind.BOOK);

		assertThat(layout.headerRow()).isEqualTo(2);
		assertThat(layout.column(ProductImportColumn.BOOK_PRICE)).isEqualTo(1);
		assertThat(layout.column(ProductImportColumn.BOOK_NAME)).isEqualTo(2);
		assertThat(layout.column(ProductImportColumn.BOOK_PUBLISHER)).isEqualTo(4);
		assertThat(layout.column(ProductImportColumn.BOOK_PUBLISH_YEAR)).isEqualTo(5);
		assertThat(layout.column(ProductImportColumn.BOOK_PAGES)).isEqualTo(6);
		assertThat(layout.column(ProductImportColumn.BOOK_VAT)).isEqualTo(10);
		assertThat(layout.column(ProductImportColumn.BOOK_ISBN)).isEqualTo(11);
		assertThat(layout.column(ProductImportColumn.BOOK_IMAGES)).isEqualTo(13);
		// Cột không bắt buộc vắng mặt: không lỗi; cột lạ ("Ghi chú", "Lỗi") bị bỏ qua
		assertThat(layout.column(ProductImportColumn.BOOK_BARCODE)).isNull();
		assertThat(layout.columns()).hasSize(12);
	}

	@Test
	void missingRequiredColumnIsAFileError() {
		XSSFSheet sheet = sheet(0, List.of("Tên sách", "Tác giả", "Nhà xuất bản", "Năm xuất bản", "Số trang",
				"Ngôn ngữ", "Nguồn gốc", "Thể loại", "VAT (%)"));

		assertThatThrownBy(() -> ImportHeaders.locate(sheet, ProductKind.BOOK))
				.isInstanceOf(IllegalArgumentException.class).hasMessageContaining("Sheet Sach thiếu cột bắt buộc")
				.hasMessageContaining("Giá bìa *");
	}

	@Test
	void sameColumnTwiceIsAFileError() {
		XSSFSheet sheet = sheet(0, List.of("Tên sách", "Tên sách", "Tác giả", "Nhà xuất bản", "Năm xuất bản",
				"Số trang", "Ngôn ngữ", "Nguồn gốc", "Thể loại", "Giá bìa", "VAT (%)"));

		assertThatThrownBy(() -> ImportHeaders.locate(sheet, ProductKind.BOOK)).hasMessageContaining("trùng tiêu đề")
				.hasMessageContaining("Tên sách");
	}

	@Test
	void headerMustBeInTheFirstRows() {
		XSSFSheet sheet = sheet(12, List.of("Tên sách", "Tác giả"));

		assertThatThrownBy(() -> ImportHeaders.locate(sheet, ProductKind.BOOK))
				.hasMessageContaining("không có dòng tiêu đề").hasMessageContaining("Tên sách *");
	}

	@Test
	void stationeryUsesItsOwnHeaders() {
		XSSFSheet sheet = sheet(0, List.of("Mã vạch", "Tên sản phẩm *", "Loại VPP", "Thương hiệu", "Màu", "Chất liệu",
				"Xuất xứ", "Trọng lượng", "Giá", "Thuế VAT (%)"));

		ImportHeaders.Layout layout = ImportHeaders.locate(sheet, ProductKind.STATIONERY);

		assertThat(layout.column(ProductImportColumn.STATIONERY_BARCODE)).isZero();
		assertThat(layout.column(ProductImportColumn.STATIONERY_TYPE)).isEqualTo(2);
		assertThat(layout.column(ProductImportColumn.STATIONERY_WEIGHT)).isEqualTo(7);
		assertThat(layout.column(ProductImportColumn.STATIONERY_PRICE)).isEqualTo(8);
		assertThat(layout.column(ProductImportColumn.STATIONERY_VAT)).isEqualTo(9);
		assertThat(layout.column(ProductImportColumn.STATIONERY_IMAGES)).isNull();
	}
}
