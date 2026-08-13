package com.omegabook.server.catalog.imports;

import static org.assertj.core.api.Assertions.assertThat;

import java.awt.Color;
import java.io.ByteArrayInputStream;
import java.nio.file.Path;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.apache.poi.ss.usermodel.DataValidation;
import org.apache.poi.ss.usermodel.DataValidationConstraint;
import org.apache.poi.ss.usermodel.Name;
import org.apache.poi.ss.usermodel.SheetVisibility;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFDataValidation;
import org.apache.poi.xssf.usermodel.XSSFPicture;
import org.apache.poi.xssf.usermodel.XSSFSheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.omegabook.common.enums.ProductImportColumn;
import com.omegabook.common.enums.ProductKind;
import com.omegabook.server.catalog.imports.ImportTestFiles.Builder;
import com.omegabook.server.catalog.imports.ImportWorkbookReader.RawRow;

/** File mẫu và file lỗi: danh sách chọn, phiên bản mẫu, file lỗi tải lên lại được. */
class ImportTemplatesTest {

	@TempDir
	Path temp;

	private static XSSFWorkbook open(byte[] data) throws Exception {
		return new XSSFWorkbook(new ByteArrayInputStream(data));
	}

	@Test
	void templateHasTheSheetsInOrderAndHiddenLists() throws Exception {
		try (XSSFWorkbook workbook = open(ImportTemplates.template(ImportTestFiles.BRANDS))) {
			assertThat(workbook.getNumberOfSheets()).isEqualTo(5);
			assertThat(List.of(workbook.getSheetName(0), workbook.getSheetName(1), workbook.getSheetName(2),
					workbook.getSheetName(3), workbook.getSheetName(4)))
					.containsExactly("HuongDan", "Sach", "VanPhongPham", "ViDu", "DanhMuc");
			assertThat(workbook.getSheetVisibility(4)).isEqualTo(SheetVisibility.HIDDEN);
			assertThat(workbook.getActiveSheetIndex()).isZero();
			assertThat(ImportWorkbookReader.templateVersion(workbook)).isEqualTo("omega-import-v1");
		}
	}

	@Test
	void namedRangesHoldTheChoiceLists() throws Exception {
		try (XSSFWorkbook workbook = open(ImportTemplates.template(ImportTestFiles.BRANDS))) {
			assertThat(values(workbook, ImportTemplates.LIST_CATEGORY)).contains("Văn học", "Thiếu nhi",
					"Sách học ngoại ngữ").hasSize(8);
			assertThat(values(workbook, ImportTemplates.LIST_ORIGIN)).containsExactly("Trong nước", "Ngoài nước");
			assertThat(values(workbook, ImportTemplates.LIST_COVER)).containsExactly("Bìa mềm", "Bìa cứng");
			assertThat(values(workbook, ImportTemplates.LIST_LANGUAGE)).contains("Tiếng Việt", "Tiếng Anh");
			assertThat(values(workbook, ImportTemplates.LIST_STATIONERY_TYPE)).contains("Bút - viết").hasSize(6);
			assertThat(values(workbook, ImportTemplates.LIST_BRAND)).containsExactly("TH0001 - Thiên Long",
					"TH0002 - Deli");
			assertThat(values(workbook, ImportTemplates.LIST_VAT)).containsExactly("0", "5", "8", "10");
			Name version = workbook.getName(ImportWorkbookReader.VERSION_NAME);
			assertThat(version.getRefersToFormula()).isEqualTo("DanhMuc!$H$2");
		}
	}

	/** Các giá trị trong vùng tên (đọc như server đọc ô). */
	private static List<String> values(XSSFWorkbook workbook, String name) {
		Name range = workbook.getName(name);
		assertThat(range).as(name).isNotNull();
		assertThat(range.getRefersToFormula()).startsWith("DanhMuc!$");
		org.apache.poi.ss.util.AreaReference area = new org.apache.poi.ss.util.AreaReference(range.getRefersToFormula(),
				org.apache.poi.ss.SpreadsheetVersion.EXCEL2007);
		XSSFSheet sheet = workbook.getSheet("DanhMuc");
		List<String> values = new java.util.ArrayList<>();
		for (org.apache.poi.ss.util.CellReference cell : area.getAllReferencedCells()) {
			var row = sheet.getRow(cell.getRow());
			String text = row == null ? null : CellValues.read(row.getCell(cell.getCol()), false).text();
			if (text != null) {
				values.add(text);
			}
		}
		return values;
	}

	@Test
	void dataSheetsHaveDropDownsTextCodeColumnsAndHeaderNotes() throws Exception {
		try (XSSFWorkbook workbook = open(ImportTemplates.template(ImportTestFiles.BRANDS))) {
			XSSFSheet books = workbook.getSheet("Sach");
			Map<Integer, XSSFDataValidation> byColumn = books.getDataValidations().stream().collect(Collectors.toMap(
					validation -> validation.getRegions().getCellRangeAddress(0).getFirstColumn(), v -> v));
			XSSFDataValidation category = byColumn.get(Builder.column(ProductImportColumn.BOOK_CATEGORY));
			assertThat(category.getValidationConstraint().getValidationType())
					.isEqualTo(DataValidationConstraint.ValidationType.LIST);
			assertThat(category.getValidationConstraint().getFormula1()).isEqualTo(ImportTemplates.LIST_CATEGORY);
			assertThat(category.getRegions().getCellRangeAddress(0).formatAsString()).isEqualTo("M2:M1001");
			assertThat(category.getErrorStyle()).isEqualTo(DataValidation.ErrorStyle.STOP);
			// Mũi tên chọn hiện ra (POI: suppressDropDownArrow=true nghĩa là showDropDown=false trong file)
			assertThat(books.getCTWorksheet().getDataValidations().getDataValidationArray())
					.allSatisfy(v -> assertThat(v.getShowDropDown()).isFalse());
			// Ngôn ngữ chỉ gợi ý: gõ tự do được
			assertThat(byColumn.get(Builder.column(ProductImportColumn.BOOK_LANGUAGE)).getShowErrorBox()).isFalse();
			assertThat(byColumn.keySet()).containsExactlyInAnyOrder(Builder.column(ProductImportColumn.BOOK_COVER),
					Builder.column(ProductImportColumn.BOOK_LANGUAGE), Builder.column(ProductImportColumn.BOOK_ORIGIN),
					Builder.column(ProductImportColumn.BOOK_CATEGORY), Builder.column(ProductImportColumn.BOOK_VAT));

			XSSFSheet stationery = workbook.getSheet("VanPhongPham");
			assertThat(stationery.getDataValidations()).extracting(v -> v.getValidationConstraint().getFormula1())
					.containsExactlyInAnyOrder(ImportTemplates.LIST_STATIONERY_TYPE, ImportTemplates.LIST_BRAND,
							ImportTemplates.LIST_VAT);

			int isbn = Builder.column(ProductImportColumn.BOOK_ISBN);
			assertThat(books.getColumnStyle(isbn).getDataFormatString()).isEqualTo("@");
			assertThat(books.getColumnStyle(Builder.column(ProductImportColumn.BOOK_BARCODE)).getDataFormatString())
					.isEqualTo("@");
			assertThat(books.getRow(0).getCell(Builder.column(ProductImportColumn.BOOK_NAME)).getStringCellValue())
					.isEqualTo("Tên sách *");
			assertThat(books.getRow(0).getCell(isbn).getStringCellValue()).isEqualTo("ISBN");
			assertThat(books.getRow(0).getCell(isbn).getCellComment().getString().getString())
					.startsWith("Không bắt buộc.").contains("ISBN-10");
			assertThat(books.getDefaultRowHeightInPoints()).isEqualTo(ImportTemplates.DATA_ROW_HEIGHT);
			assertThat(books.getPaneInformation().isFreezePane()).isTrue();
		}
	}

	@Test
	void exampleSheetHasSamplePicturesInsideTheImageColumn() throws Exception {
		try (XSSFWorkbook workbook = open(ImportTemplates.template(List.of()))) {
			XSSFSheet example = workbook.getSheet("ViDu");
			SheetPictures pictures = new SheetPictures(example);
			List<SheetPictures.Placed> placed = pictures.pictures();
			assertThat(placed).hasSize(5);
			int bookImages = Builder.column(ProductImportColumn.BOOK_IMAGES);
			int stationeryImages = Builder.column(ProductImportColumn.STATIONERY_IMAGES);
			assertThat(placed).allSatisfy(picture -> {
				assertThat(pictures.columnAt(picture.centreX())).isIn(bookImages, stationeryImages);
				assertThat(pictures.rowAt(picture.centreY())).isIn(1, 2, 5, 6);
				assertThat(picture.picture().getPictureData().getPictureType()).isEqualTo(Workbook.PICTURE_TYPE_PNG);
			});
			// Dòng thứ hai có hai ảnh: ảnh chính ở bên trái
			assertThat(placed.stream().filter(p -> pictures.rowAt(p.centreY()) == 2)).hasSize(2);
		}
	}

	@Test
	void errorFileKeepsTheLayoutAndPicturesAndCanBeUploadedAgain() throws Exception {
		byte[] main = ImportTestFiles.png(90, 120, Color.RED);
		byte[] second = ImportTestFiles.jpeg(120, 90, Color.BLUE);
		Map<String, String> cells = Map.of("isbn", "9786041234567", "name", "Sách sai giá", "author", "Tô Hoài",
				"publishYear", "2020", "price", "12.5", "vat", "5");
		Map<ProductKind, List<ImportTemplates.ErrorRow>> rows = new EnumMap<>(ProductKind.class);
		rows.put(ProductKind.BOOK, List.of(new ImportTemplates.ErrorRow(7, cells,
				"Dòng 7 file gốc: Giá bìa: Giá phải là số nguyên đồng",
				List.of(new ImportTemplates.PictureData(main, Workbook.PICTURE_TYPE_PNG, 90, 120),
						new ImportTemplates.PictureData(second, Workbook.PICTURE_TYPE_JPEG, 120, 90)))));

		byte[] file = ImportTemplates.errors(ImportTestFiles.BRANDS, rows);

		try (XSSFWorkbook workbook = open(file)) {
			assertThat(workbook.getSheet("ViDu")).isNull();
			XSSFSheet books = workbook.getSheet("Sach");
			assertThat(workbook.getActiveSheetIndex()).isEqualTo(workbook.getSheetIndex(books));
			int errorColumn = ProductImportColumn.of(ProductKind.BOOK).size();
			assertThat(books.getRow(0).getCell(errorColumn).getStringCellValue()).isEqualTo("Lỗi");
			assertThat(books.getRow(1).getCell(errorColumn).getStringCellValue()).startsWith("Dòng 7 file gốc");
			assertThat(books.getRow(1).getCell(Builder.column(ProductImportColumn.BOOK_PRICE)).getStringCellValue())
					.isEqualTo("12.5");
			assertThat(books.getRow(1).getCell(Builder.column(ProductImportColumn.BOOK_PUBLISH_YEAR))
					.getNumericCellValue()).isEqualTo(2020);
			assertThat(books.getDrawingPatriarch().getShapes()).filteredOn(XSSFPicture.class::isInstance).hasSize(2);
			assertThat(workbook.getSheet("VanPhongPham").getLastRowNum()).isZero();
		}

		// Sửa xong tải lên lại: đọc đúng dòng, ảnh đúng thứ tự, nằm trong cột Ảnh; cột "Lỗi" bị bỏ qua
		List<RawRow> reread = ImportWorkbookReader.read(ImportTestFiles.write(temp, file), 1000, 5L * 1024 * 1024);
		assertThat(reread).hasSize(1);
		RawRow row = reread.get(0);
		assertThat(row.rowNumber()).isEqualTo(2);
		assertThat(row.cells().get(ProductImportColumn.BOOK_ISBN).text()).isEqualTo("9786041234567");
		assertThat(row.pictures()).extracting(ImportWorkbookReader.Picture::data).containsExactly(main, second);
		assertThat(row.pictures()).allSatisfy(picture -> assertThat(picture.error()).isNull());
	}

	@Test
	void manyPicturesInOneErrorRowStayInsideTheImageColumn() throws Exception {
		List<ImportTemplates.PictureData> pictures = new java.util.ArrayList<>();
		for (int i = 0; i < 10; i++) {
			pictures.add(new ImportTemplates.PictureData(ImportTestFiles.png(60 + i, 80, Color.GRAY),
					Workbook.PICTURE_TYPE_PNG, 60 + i, 80));
		}
		Map<ProductKind, List<ImportTemplates.ErrorRow>> rows = Map.of(ProductKind.STATIONERY,
				List.of(new ImportTemplates.ErrorRow(3, Map.of("name", "Bút"), "Dòng 3 file gốc: ...", pictures)));

		byte[] file = ImportTemplates.errors(List.of(), rows);

		List<RawRow> reread = ImportWorkbookReader.read(ImportTestFiles.write(temp, file), 1000, 5L * 1024 * 1024);
		assertThat(reread).singleElement().satisfies(row -> {
			assertThat(row.pictures()).hasSize(10).allSatisfy(picture -> assertThat(picture.error()).isNull());
			assertThat(row.pictures()).extracting(ImportWorkbookReader.Picture::data)
					.containsExactlyElementsOf(pictures.stream().map(ImportTemplates.PictureData::data).toList());
		});
	}

	@Test
	void pictureTypesFollowTheStoredContentTypeOrTheOriginalExtension() {
		assertThat(ImportTemplates.pictureType("image/jpeg", null)).isEqualTo(Workbook.PICTURE_TYPE_JPEG);
		assertThat(ImportTemplates.pictureType(null, "EMF")).isEqualTo(Workbook.PICTURE_TYPE_EMF);
		assertThat(ImportTemplates.pictureType(null, "svg")).isEqualTo(-1);
		assertThat(ImportTemplates.pictureType(null, null)).isEqualTo(-1);
	}
}
