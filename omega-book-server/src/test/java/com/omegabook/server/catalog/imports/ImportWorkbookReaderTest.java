package com.omegabook.server.catalog.imports;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import org.apache.poi.hssf.usermodel.HSSFWorkbook;
import org.apache.poi.ss.usermodel.FormulaError;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.util.Units;
import org.apache.poi.xssf.usermodel.XSSFCell;
import org.apache.poi.xssf.usermodel.XSSFClientAnchor;
import org.apache.poi.xssf.usermodel.XSSFDrawing;
import org.apache.poi.xssf.usermodel.XSSFPicture;
import org.apache.poi.xssf.usermodel.XSSFShapeGroup;
import org.apache.poi.xssf.usermodel.XSSFSheet;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.openxmlformats.schemas.drawingml.x2006.main.CTGroupTransform2D;
import org.openxmlformats.schemas.drawingml.x2006.main.CTTransform2D;
import org.openxmlformats.schemas.spreadsheetml.x2006.main.STCellType;

import com.omegabook.common.enums.ProductImportColumn;
import com.omegabook.common.enums.ProductKind;
import com.omegabook.common.error.ApiErrorCode;
import com.omegabook.server.catalog.imports.ImportTestFiles.Builder;
import com.omegabook.server.catalog.imports.ImportWorkbookReader.RawRow;
import com.omegabook.server.common.ApiException;

/**
 * Đọc file theo mẫu: ghép ảnh nổi vào dòng theo tâm ảnh, lỗi ô, lỗi cả file. File dựng trong bộ nhớ từ file mẫu thật.
 */
class ImportWorkbookReaderTest {

	private static final long MAX_PICTURE = 5L * 1024 * 1024;
	private static final byte[] RED = ImportTestFiles.png(40, 60, Color.RED);
	private static final byte[] BLUE = ImportTestFiles.png(50, 60, Color.BLUE);
	private static final byte[] GREEN = ImportTestFiles.png(60, 60, Color.GREEN);

	@TempDir
	Path temp;

	private static final int IMAGE_COLUMN = Builder.column(ProductImportColumn.BOOK_IMAGES);

	private List<RawRow> read(Builder builder) {
		return ImportWorkbookReader.read(builder.write(temp), 1000, MAX_PICTURE);
	}

	private static RawRow row(List<RawRow> rows, int rowNumber) {
		return rows.stream().filter(row -> row.rowNumber() == rowNumber).findFirst()
				.orElseThrow(() -> new AssertionError("Không có dòng " + rowNumber));
	}

	private static Builder twoBooks() {
		return ImportTestFiles.fromTemplate().row(1, ImportTestFiles.book(ImportTestFiles.isbn(1), "Sách A"))
				.row(2, ImportTestFiles.book(ImportTestFiles.isbn(2), "Sách B"));
	}

	@Test
	void templateItselfHasNoDataRows() {
		Path file = ImportTestFiles.write(temp, ImportTemplates.template(ImportTestFiles.BRANDS));

		assertThat(ImportWorkbookReader.read(file, 1000, MAX_PICTURE)).isEmpty();
	}

	@Test
	void cellsAreReadByColumnWithRowNumbersAsExcelShowsThem() {
		Builder builder = twoBooks().row(1, ImportTestFiles.stationery(ImportTestFiles.barcode(7), "Bút bi"));

		List<RawRow> rows = read(builder);

		assertThat(rows).extracting(RawRow::sheet, RawRow::rowNumber).containsExactly(
				org.assertj.core.groups.Tuple.tuple("Sach", 2), org.assertj.core.groups.Tuple.tuple("Sach", 3),
				org.assertj.core.groups.Tuple.tuple("VanPhongPham", 2));
		RawRow first = rows.get(0);
		assertThat(first.kind()).isEqualTo(ProductKind.BOOK);
		assertThat(first.cells().get(ProductImportColumn.BOOK_ISBN).text()).isEqualTo(ImportTestFiles.isbn(1));
		assertThat(first.cells().get(ProductImportColumn.BOOK_PRICE).text()).isEqualTo("120000");
		assertThat(first.cells().get(ProductImportColumn.BOOK_PRICE).numeric()).isTrue();
		assertThat(rows.get(2).cells().get(ProductImportColumn.STATIONERY_PRICE).text()).isEqualTo("5.000đ");
		assertThat(first.errors()).isEmpty();
		assertThat(first.pictures()).isEmpty();
	}

	@Test
	void emptyRowsAndTextInTheImageColumnAreIgnored() {
		Builder builder = twoBooks().cell(1, ProductImportColumn.BOOK_IMAGES, "xem ảnh bìa");
		builder.cell(4, ProductImportColumn.BOOK_NAME, "   ");
		builder.cell(5, ProductImportColumn.BOOK_AUTHOR, " ");

		List<RawRow> rows = read(builder);

		assertThat(rows).extracting(RawRow::rowNumber).containsExactly(2, 3);
		assertThat(rows.get(0).cells()).doesNotContainKey(ProductImportColumn.BOOK_IMAGES);
	}

	@Test
	void pictureDraggedHalfIntoTheNextRowBelongsToTheRowHoldingItsCentre() {
		Builder builder = twoBooks();
		// Ảnh đỏ nằm gọn trong dòng 2
		builder.picture(ProductKind.BOOK, RED, IMAGE_COLUMN, 10, 60, 1, 10, 1, 70);
		// Ảnh xanh bắt đầu ở dòng 2 (cách mép trên 60pt) và kéo xuống dòng 3 (30pt): tâm ở dòng 3. Ghép theo góc trên
		// sẽ gán nhầm sang dòng 2.
		builder.picture(ProductKind.BOOK, BLUE, IMAGE_COLUMN, 80, 140, 1, 60, 2, 30);

		List<RawRow> rows = read(builder);

		assertThat(row(rows, 2).pictures()).extracting(ImportWorkbookReader.Picture::data).containsExactly(RED);
		assertThat(row(rows, 3).pictures()).extracting(ImportWorkbookReader.Picture::data).containsExactly(BLUE);
		assertThat(row(rows, 3).pictures().get(0).error()).isNull();
		assertThat(row(rows, 3).pictures().get(0).extension()).isEqualTo("png");
	}

	@Test
	void picturesInOneCellAreOrderedLeftToRightWhateverTheDrawingOrder() {
		Builder builder = twoBooks();
		builder.pictureInCell(ProductKind.BOOK, 1, GREEN, 150, 200);
		builder.pictureInCell(ProductKind.BOOK, 1, RED, 10, 60);
		builder.pictureInCell(ProductKind.BOOK, 1, BLUE, 80, 130);

		List<RawRow> rows = read(builder);

		assertThat(row(rows, 2).pictures()).extracting(ImportWorkbookReader.Picture::data).containsExactly(RED, BLUE,
				GREEN);
		assertThat(row(rows, 3).pictures()).isEmpty();
	}

	@Test
	void pictureOutsideTheImageColumnIsARowError() {
		Builder builder = twoBooks();
		int nameColumn = Builder.column(ProductImportColumn.BOOK_NAME);
		builder.picture(ProductKind.BOOK, RED, nameColumn, 10, 60, 1, 10, 1, 70);

		RawRow row = row(read(builder), 2);

		assertThat(row.pictures()).hasSize(1);
		assertThat(row.pictures().get(0).error()).contains("ngoài cột \"Ảnh\"").contains("cột C");
		// Ảnh vẫn được đọc ra để chèn lại vào file lỗi
		assertThat(row.pictures().get(0).data()).isEqualTo(RED);
	}

	@Test
	void picturesInsideGroupShapesAreMappedThroughTheGroupTransform() {
		Builder builder = twoBooks();
		XSSFSheet sheet = builder.sheet(ProductKind.BOOK);
		XSSFDrawing drawing = sheet.createDrawingPatriarch();
		// Nhóm phủ đúng dòng 2 và 3 của cột Ảnh; hệ toạ độ con 1000 x 2000
		XSSFClientAnchor anchor = new XSSFClientAnchor(10 * Units.EMU_PER_PIXEL, 0, 190 * Units.EMU_PER_PIXEL, 0,
				IMAGE_COLUMN, 1, IMAGE_COLUMN, 3);
		XSSFShapeGroup group = drawing.createGroup(anchor);
		group.setCoordinates(0, 0, 1000, 2000);
		// Ảnh đỏ ở nửa trên của nhóm (dòng 2)
		XSSFPicture red = group.createPicture(new XSSFClientAnchor(), builder.workbook.addPicture(RED,
				org.apache.poi.ss.usermodel.Workbook.PICTURE_TYPE_PNG));
		place(red, 100, 100, 800, 800);
		// Nhóm lồng ở nửa dưới (dòng 3), hệ toạ độ con riêng 500 x 500, chứa ảnh xanh
		XSSFShapeGroup nested = group.createGroup(new org.apache.poi.xssf.usermodel.XSSFChildAnchor(0, 1000, 1000, 2000));
		CTGroupTransform2D xfrm = nested.getCTGroupShape().getGrpSpPr().getXfrm();
		xfrm.getOff().setX(0L);
		xfrm.getOff().setY(1000L);
		xfrm.getExt().setCx(1000);
		xfrm.getExt().setCy(1000);
		xfrm.getChOff().setX(0L);
		xfrm.getChOff().setY(0L);
		xfrm.getChExt().setCx(500);
		xfrm.getChExt().setCy(500);
		XSSFPicture blue = nested.createPicture(new XSSFClientAnchor(), builder.workbook.addPicture(BLUE,
				org.apache.poi.ss.usermodel.Workbook.PICTURE_TYPE_PNG));
		place(blue, 50, 50, 400, 400);

		List<RawRow> rows = read(builder);

		assertThat(row(rows, 2).pictures()).extracting(ImportWorkbookReader.Picture::data).containsExactly(RED);
		assertThat(row(rows, 3).pictures()).extracting(ImportWorkbookReader.Picture::data).containsExactly(BLUE);
		assertThat(row(rows, 2).pictures().get(0).error()).isNull();
	}

	/** Vị trí, kích thước của ảnh trong hệ toạ độ con của nhóm chứa nó. */
	private static void place(XSSFPicture picture, long x, long y, long cx, long cy) {
		var spPr = picture.getCTPicture().getSpPr();
		CTTransform2D t = spPr.isSetXfrm() ? spPr.getXfrm() : spPr.addNewXfrm();
		(t.isSetOff() ? t.getOff() : t.addNewOff()).setX(x);
		t.getOff().setY(y);
		(t.isSetExt() ? t.getExt() : t.addNewExt()).setCx(cx);
		t.getExt().setCy(cy);
	}

	@Test
	void rowWithOnlyAPictureIsKeptAndPicturesInTheHeaderAreIgnored() {
		Builder builder = twoBooks();
		builder.pictureInCell(ProductKind.BOOK, 4, RED, 10, 60);
		builder.picture(ProductKind.BOOK, BLUE, IMAGE_COLUMN, 10, 60, 0, 2, 0, 30);

		List<RawRow> rows = read(builder);

		assertThat(rows).extracting(RawRow::rowNumber).containsExactly(2, 3, 5);
		assertThat(row(rows, 5).cells()).isEmpty();
		assertThat(row(rows, 5).pictures()).hasSize(1);
		assertThat(row(rows, 2).pictures()).isEmpty();
	}

	@Test
	void picturesThatAreTooHeavyAreNotLoaded() {
		Builder builder = twoBooks();
		builder.pictureInCell(ProductKind.BOOK, 1, RED, 10, 60);

		List<RawRow> rows = ImportWorkbookReader.read(builder.write(temp), 1000, 100);

		ImportWorkbookReader.Picture picture = row(rows, 2).pictures().get(0);
		assertThat(picture.data()).isNull();
		assertThat(picture.size()).isEqualTo(RED.length);
		assertThat(picture.error()).contains("tối đa");
	}

	@Test
	void picturesPlacedInCellsByExcelOrWpsAreRowErrorsWithInstructions() {
		Builder builder = twoBooks();
		XSSFSheet sheet = builder.sheet(ProductKind.BOOK);
		XSSFCell placeInCell = sheet.getRow(1).createCell(IMAGE_COLUMN);
		placeInCell.setCellErrorValue(FormulaError.VALUE);
		placeInCell.getCTCell().setVm(1);
		XSSFCell dispimg = sheet.getRow(2).createCell(IMAGE_COLUMN);
		dispimg.getCTCell().addNewF().setStringValue("_xlfn.DISPIMG(\"ID_7F3A\",1)");
		dispimg.getCTCell().setT(STCellType.STR);
		dispimg.getCTCell().setV("=DISPIMG(\"ID_7F3A\",1)");

		List<RawRow> rows = read(builder);

		assertThat(row(rows, 2).errors()).containsEntry("images", List.of(CellValues.PLACE_IN_CELL_MESSAGE));
		assertThat(row(rows, 3).errors()).containsEntry("images", List.of(CellValues.DISPIMG_MESSAGE));
	}

	@Test
	void mergedCellsInTheDataAreaAreRowErrors() {
		Builder builder = twoBooks();
		int nameColumn = Builder.column(ProductImportColumn.BOOK_NAME);
		builder.sheet(ProductKind.BOOK).addMergedRegion(new CellRangeAddress(1, 2, nameColumn, nameColumn));

		List<RawRow> rows = read(builder);

		assertThat(row(rows, 2).errors().get("row")).singleElement().asString().contains("Ô gộp C2:C3");
		assertThat(row(rows, 3).errors().get("row")).singleElement().asString().contains("Unmerge");
	}

	@Test
	void sheetsAreRecognisedWithAccentsAndCodesStayDigits() {
		Builder builder = twoBooks().cell(1, ProductImportColumn.BOOK_ISBN, 9786041234567L);
		builder.workbook.setSheetName(builder.workbook.getSheetIndex("Sach"), "Sách");

		List<RawRow> rows = read(builder);

		assertThat(rows).hasSize(2).allSatisfy(row -> assertThat(row.sheet()).isEqualTo("Sach"));
		assertThat(rows.get(0).cells().get(ProductImportColumn.BOOK_ISBN).text()).isEqualTo("9786041234567");
	}

	@Test
	void tooManyRowsIsAFileError() {
		Builder builder = twoBooks().row(3, ImportTestFiles.book(ImportTestFiles.isbn(3), "Sách C"));
		Path file = builder.write(temp);

		assertThatThrownBy(() -> ImportWorkbookReader.read(file, 2, MAX_PICTURE)).isInstanceOf(ApiException.class)
				.hasMessageContaining("hơn 2 dòng").satisfies(e -> assertThat(((ApiException) e).getCode())
						.isEqualTo(ApiErrorCode.IMPORT_FILE_INVALID));
	}

	@Test
	void missingRequiredColumnIsAFileError() {
		Builder builder = twoBooks();
		XSSFSheet sheet = builder.sheet(ProductKind.BOOK);
		sheet.getRow(0).removeCell(sheet.getRow(0).getCell(Builder.column(ProductImportColumn.BOOK_PRICE)));

		assertThatThrownBy(() -> read(builder)).isInstanceOf(ApiException.class)
				.hasMessageContaining("Sheet Sach thiếu cột bắt buộc: Giá bìa *");
	}

	@Test
	void fileWithoutTemplateVersionIsRejected() {
		Builder builder = twoBooks();
		builder.workbook.removeName(builder.workbook.getName(ImportWorkbookReader.VERSION_NAME));
		builder.workbook.getSheet(ImportWorkbookReader.LISTS_SHEET).getRow(1).getCell(7).setBlank();

		assertThatThrownBy(() -> read(builder)).isInstanceOf(ApiException.class)
				.hasMessageContaining("không thấy phiên bản mẫu");
	}

	@Test
	void oldTemplateVersionIsRejected() {
		Builder builder = twoBooks();
		builder.workbook.getSheet(ImportWorkbookReader.LISTS_SHEET).getRow(1).getCell(7).setCellValue("omega-import-v0");

		assertThatThrownBy(() -> read(builder)).isInstanceOf(ApiException.class)
				.hasMessageContaining("\"omega-import-v0\" không còn được hỗ trợ");
	}

	@Test
	void notAnXlsxFileIsRejectedWithAHint() throws Exception {
		Path text = Files.writeString(temp.resolve("ban-ghi.xlsx"), "Tên sách;Giá\nA;1000");
		ByteArrayOutputStream xls = new ByteArrayOutputStream();
		try (HSSFWorkbook old = new HSSFWorkbook()) {
			old.createSheet("Sach");
			old.write(xls);
		}
		Path oldFile = ImportTestFiles.write(temp, xls.toByteArray());

		assertThatThrownBy(() -> ImportWorkbookReader.read(text, 1000, MAX_PICTURE)).isInstanceOf(ApiException.class)
				.hasMessageContaining(".xlsx");
		assertThatThrownBy(() -> ImportWorkbookReader.read(oldFile, 1000, MAX_PICTURE))
				.isInstanceOf(ApiException.class).hasMessageContaining("Excel cũ (.xls)");
	}

	@Test
	void onePicturePastedManyTimesIsReadOnceAndShared() {
		Builder builder = twoBooks();
		XSSFDrawing drawing = builder.sheet(ProductKind.BOOK).createDrawingPatriarch();
		int index = builder.workbook.addPicture(RED, org.apache.poi.ss.usermodel.Workbook.PICTURE_TYPE_PNG);
		for (int i = 0; i < 12; i++) {
			int row = 1 + i % 2;
			drawing.createPicture(new XSSFClientAnchor(i * 10 * Units.EMU_PER_PIXEL,
					(int) (10 * Units.EMU_PER_POINT), (i * 10 + 8) * Units.EMU_PER_PIXEL,
					(int) (70 * Units.EMU_PER_POINT), IMAGE_COLUMN, row, IMAGE_COLUMN, row), index);
		}

		List<RawRow> rows = read(builder);

		List<ImportWorkbookReader.Picture> all = rows.stream().flatMap(row -> row.pictures().stream()).toList();
		assertThat(all).hasSize(12);
		assertThat(all).allSatisfy(picture -> {
			assertThat(picture.data()).isSameAs(all.get(0).data()).isEqualTo(RED);
			assertThat(picture.part()).isEqualTo(all.get(0).part()).startsWith("/xl/media/");
		});
	}

	@Test
	void tooManyPicturesInTheFileIsAFileError() {
		Builder builder = twoBooks();
		builder.pictureInCell(ProductKind.BOOK, 1, RED, 10, 60);
		builder.pictureInCell(ProductKind.BOOK, 1, BLUE, 80, 130);
		builder.pictureInCell(ProductKind.BOOK, 2, GREEN, 10, 60);
		Path file = builder.write(temp);

		// 2 dòng x 1 ảnh mỗi sản phẩm: tối đa 2 ảnh trong file
		assertThatThrownBy(() -> ImportWorkbookReader.read(file, 2, MAX_PICTURE, 1)).isInstanceOf(ApiException.class)
				.hasMessageContaining("hơn 2 ảnh");
		assertThat(ImportWorkbookReader.read(file, 2, MAX_PICTURE, 2)).hasSize(2);
	}

	@Test
	void copiedDataSheetWithRowsIsAFileProblemButAnEmptyCopyIsIgnored() {
		Builder builder = twoBooks();
		XSSFSheet copy = builder.workbook.cloneSheet(builder.workbook.getSheetIndex("Sach"));
		assertThat(copy.getSheetName()).isEqualTo("Sach (2)");
		Path withRows = builder.write(temp);

		assertThatThrownBy(() -> ImportWorkbookReader.read(withRows, 1000, MAX_PICTURE))
				.isInstanceOf(ApiException.class).hasMessageContaining("Sheet \"Sach (2)\" có dữ liệu sản phẩm")
				.satisfies(e -> assertThat(((ApiException) e).getProperties()).containsKey("problems"));

		Builder empty = twoBooks();
		XSSFSheet emptyCopy = empty.workbook.cloneSheet(empty.workbook.getSheetIndex("Sach"));
		for (int r = emptyCopy.getLastRowNum(); r >= 1; r--) {
			if (emptyCopy.getRow(r) != null) {
				emptyCopy.removeRow(emptyCopy.getRow(r));
			}
		}
		assertThat(ImportWorkbookReader.read(empty.write(temp), 1000, MAX_PICTURE)).hasSize(2);
	}

	@Test
	void renamedSheetWithTheTemplateHeaderAndRowsIsAFileProblem() {
		Builder builder = twoBooks();
		builder.workbook.setSheetName(builder.workbook.getSheetIndex("Sach"), "Sheet1");
		builder.row(1, ImportTestFiles.stationery(ImportTestFiles.barcode(7), "Bút bi"));

		assertThatThrownBy(() -> read(builder)).isInstanceOf(ApiException.class)
				.hasMessageContaining("Sheet \"Sheet1\" có dữ liệu sản phẩm").hasMessageContaining("sang sheet Sach");
	}

	@Test
	void fileWithoutDataSheetsIsRejected() {
		Builder builder = ImportTestFiles.fromTemplate();
		builder.workbook.setSheetName(builder.workbook.getSheetIndex("Sach"), "Sheet1");
		builder.workbook.setSheetName(builder.workbook.getSheetIndex("VanPhongPham"), "Sheet2");

		assertThatThrownBy(() -> read(builder)).isInstanceOf(ApiException.class)
				.hasMessageContaining("không có sheet Sach hoặc VanPhongPham");
	}

	@Test
	void rowErrorsAreCollectedPerColumn() {
		Map<ProductImportColumn, Object> values = ImportTestFiles.book(null, "Sách lỗi");
		Builder builder = ImportTestFiles.fromTemplate().row(1, values);
		XSSFCell year = builder.sheet(ProductKind.BOOK).getRow(1)
				.getCell(Builder.column(ProductImportColumn.BOOK_PUBLISH_YEAR));
		year.setCellErrorValue(FormulaError.REF);

		RawRow row = row(read(builder), 2);

		assertThat(row.errors()).containsOnlyKeys("publishYear");
		assertThat(row.errors().get("publishYear")).singleElement().asString().contains("#REF!");
	}
}
