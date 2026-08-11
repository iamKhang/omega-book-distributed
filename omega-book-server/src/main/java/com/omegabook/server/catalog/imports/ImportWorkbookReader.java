package com.omegabook.server.catalog.imports;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

import org.apache.poi.ooxml.POIXMLException;
import org.apache.poi.openxml4j.exceptions.InvalidFormatException;
import org.apache.poi.openxml4j.exceptions.OLE2NotOfficeXmlFileException;
import org.apache.poi.openxml4j.opc.OPCPackage;
import org.apache.poi.openxml4j.opc.PackageAccess;
import org.apache.poi.openxml4j.util.ZipSecureFile;
import org.apache.poi.ss.SpreadsheetVersion;
import org.apache.poi.ss.usermodel.Name;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.util.AreaReference;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.ss.util.CellReference;
import org.apache.poi.xssf.usermodel.XSSFDrawing;
import org.apache.poi.xssf.usermodel.XSSFPictureData;
import org.apache.poi.xssf.usermodel.XSSFSheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.omegabook.common.enums.ProductImportColumn;
import com.omegabook.common.enums.ProductKind;
import com.omegabook.common.error.ApiErrorCode;
import com.omegabook.server.catalog.ImageFormats;
import com.omegabook.server.catalog.imports.CellValues.CellRead;
import com.omegabook.server.common.ApiException;

/**
 * Đọc file .xlsx theo mẫu nhập sản phẩm: kiểm tra phiên bản mẫu, tìm sheet {@code Sach}, {@code VanPhongPham}, dòng
 * tiêu đề, đọc từng dòng có dữ liệu và ghép ảnh nổi vào dòng theo tâm ảnh. Lỗi của cả file ném
 * {@link ApiException} {@code IMPORT_FILE_INVALID}; lỗi của một ô, một dòng ghi vào dòng đó.
 */
final class ImportWorkbookReader {

	private static final Logger log = LoggerFactory.getLogger(ImportWorkbookReader.class);

	/** Tên sheet trong file mẫu (cũng là giá trị cột ProductImportRow.sheet). */
	static final String BOOK_SHEET = "Sach";
	static final String STATIONERY_SHEET = "VanPhongPham";
	/** Tên vùng (defined name) trỏ tới ô phiên bản mẫu trong sheet ẩn DanhMuc. */
	static final String VERSION_NAME = "PhienBanMau";
	static final String LISTS_SHEET = "DanhMuc";
	/** Ô phiên bản khi không có tên vùng (DanhMuc!H2). */
	static final String VERSION_CELL = "H2";
	static final String TEMPLATE_VERSION = "omega-import-v1";
	private static final Set<String> SUPPORTED_VERSIONS = Set.of(TEMPLATE_VERSION);

	/**
	 * Giới hạn giải nén của MỘT phần trong file (một sheet, một ảnh): file 1.000 dòng hợp lệ chỉ vài MB, ảnh hợp lệ tối
	 * đa 5 MB. Giữ cơ chế chống zip bomb của POI (tỉ lệ nén tối thiểu 1%), chỉ hạ mức này từ 4 GB xuống.
	 */
	static final long MAX_ENTRY_BYTES = 100L * 1024 * 1024;
	/**
	 * Số phần (file con) tối đa trong file .xlsx: POI mặc định 1.000, không đủ cho 1.000 dòng có ảnh (mỗi ảnh là một
	 * phần). Nâng vừa đủ: 1.000 dòng x 10 ảnh cộng các phần khác (sheet, drawing, quan hệ, ghi chú...).
	 */
	static final long MAX_ZIP_ENTRIES = 11_000;
	/**
	 * Tổng dung lượng ảnh đọc ra từ một file, tính mỗi ảnh (phần trong file) một lần dù được dán nhiều chỗ. Ảnh JPEG,
	 * PNG, GIF gần như không nén thêm được, nên file 50 MB hợp lệ không thể có nhiều hơn mức này.
	 */
	static final long MAX_TOTAL_PICTURE_BYTES = 100L * 1024 * 1024;
	/**
	 * Tổng số điểm ảnh (rộng x cao đọc ở phần đầu ảnh, mỗi ảnh tính một lần) của một file: chặn file nhỏ chứa nhiều ảnh
	 * nén cực cao (PNG một màu 40 megapixel chỉ vài KB) làm máy chủ tốn hàng phút giải mã. File hợp lệ 50 MB thường
	 * chỉ vài trăm megapixel.
	 */
	static final long MAX_TOTAL_PIXELS = 1_000_000_000L;

	static {
		ZipSecureFile.setMaxEntrySize(MAX_ENTRY_BYTES);
		if (ZipSecureFile.getMaxFileCount() < MAX_ZIP_ENTRIES) {
			ZipSecureFile.setMaxFileCount(MAX_ZIP_ENTRIES);
		}
	}

	/**
	 * Một ảnh nổi đã ghép vào dòng.
	 *
	 * @param data      nội dung ảnh như trong file; {@code null} nếu không đọc (ảnh liên kết ngoài, ảnh quá nặng)
	 * @param extension đuôi ảnh theo Excel (png, jpeg, emf...), {@code null} nếu không biết
	 * @param size      dung lượng ảnh (byte)
	 * @param centreX   hoành độ tâm ảnh (EMU), để xếp ảnh từ trái sang phải
	 * @param error     lỗi đã biết khi đọc (nằm ngoài cột Ảnh, liên kết ngoài, quá nặng), {@code null} nếu chưa có
	 * @param part      tên phần ảnh trong file (/xl/media/image1.png): nhiều ảnh nổi có thể dùng chung một phần, khi đó
	 *                  dùng chung cả mảng {@code data}; {@code null} nếu là ảnh liên kết ngoài
	 */
	record Picture(byte[] data, String extension, long size, long centreX, String error, String part) {
	}

	/**
	 * Một dòng có dữ liệu.
	 *
	 * @param rowNumber số dòng như Excel hiển thị (bắt đầu từ 1)
	 * @param errors    lỗi đọc ô (công thức lỗi, ảnh trong ô, ô gộp...) theo khoá cột
	 * @param pictures  ảnh theo thứ tự trái sang phải
	 */
	record RawRow(String sheet, ProductKind kind, int rowNumber, Map<ProductImportColumn, CellRead> cells,
			Map<String, List<String>> errors, List<Picture> pictures) {
	}

	private ImportWorkbookReader() {
	}

	/** Như {@link #read(Path, int, long, int)} với tối đa 10 ảnh mỗi sản phẩm. */
	static List<RawRow> read(Path file, int maxRows, long maxPictureBytes) {
		return read(file, maxRows, maxPictureBytes, 10);
	}

	/**
	 * @param maxRows             số dòng dữ liệu tối đa (cộng mọi sheet)
	 * @param maxPictureBytes     dung lượng tối đa một ảnh: ảnh nặng hơn không được đọc ra (chỉ báo lỗi)
	 * @param maxImagesPerProduct số ảnh tối đa một sản phẩm: cả file có tối đa {@code maxRows x maxImagesPerProduct}
	 *                            ảnh nổi ở vùng dữ liệu
	 * @return các dòng có dữ liệu: sheet sách trước, theo số dòng
	 */
	static List<RawRow> read(Path file, int maxRows, long maxPictureBytes, int maxImagesPerProduct) {
		OPCPackage pkg;
		try {
			pkg = OPCPackage.open(file.toFile(), PackageAccess.READ);
		} catch (InvalidFormatException | IllegalArgumentException | POIXMLException
				| org.apache.poi.openxml4j.exceptions.OpenXML4JRuntimeException e) {
			// IllegalArgumentException gồm cả EmptyFileException, NotOfficeXmlFileException, OLE2NotOfficeXmlFileException
			throw notXlsx(e);
		}
		try {
			XSSFWorkbook workbook = new XSSFWorkbook(pkg);
			requireTemplateVersion(workbook);
			return readSheets(workbook, new Limits(maxRows, maxPictureBytes, maxImagesPerProduct));
		} catch (IOException | POIXMLException | org.apache.poi.util.RecordFormatException
				| org.apache.poi.openxml4j.exceptions.OpenXML4JRuntimeException | IllegalStateException e) {
			throw unreadable(e);
		} finally {
			// Mở chỉ đọc: revert để không ghi gì vào file và đóng file
			pkg.revert();
		}
	}

	private static ApiException notXlsx(Exception e) {
		if (e instanceof OLE2NotOfficeXmlFileException) {
			return invalid("File là định dạng Excel cũ (.xls). Hãy mở bằng Excel và lưu lại dạng .xlsx (Excel "
					+ "Workbook) rồi tải lên");
		}
		ApiException suspicious = suspicious(e);
		if (suspicious != null) {
			return suspicious;
		}
		log.info("File nhập không phải .xlsx: {}", e.toString());
		return invalid("Không đọc được file: chỉ nhận file Excel .xlsx theo mẫu nhập sản phẩm");
	}

	private static ApiException unreadable(Exception e) {
		ApiException suspicious = suspicious(e);
		if (suspicious != null) {
			return suspicious;
		}
		log.info("Không đọc được file nhập: {}", e.toString());
		return invalid("Không đọc được file .xlsx (file hỏng hoặc không đúng định dạng)");
	}

	/** Lỗi chống file độc hại của POI (zip bomb, quá nhiều phần): tìm trong cả chuỗi nguyên nhân. */
	private static ApiException suspicious(Throwable e) {
		for (Throwable t = e; t != null; t = t.getCause() == t ? null : t.getCause()) {
			String message = String.valueOf(t.getMessage()).toLowerCase(Locale.ROOT);
			if (message.contains("zip bomb") || message.contains("potentially malicious")
					|| message.contains("possibly malicious")) {
				log.warn("File nhập bị chặn bởi cơ chế chống file độc hại: {}", t.getMessage());
				return invalid("File có phần nén bất thường, quá lớn hoặc quá nhiều thành phần (nghi là file độc hại) "
						+ "nên không được đọc. Hãy mở bằng Excel, lưu lại (hoặc chia nhỏ file) rồi tải lên");
			}
		}
		return null;
	}

	static ApiException invalid(String message) {
		return new ApiException(ApiErrorCode.IMPORT_FILE_INVALID, message);
	}

	// ------------------------------------------------------------------------------------------------ phiên bản

	private static void requireTemplateVersion(XSSFWorkbook workbook) {
		String version = templateVersion(workbook);
		if (version == null) {
			throw invalid("File không theo mẫu nhập sản phẩm (không thấy phiên bản mẫu). Hãy tải file mẫu mới, chép "
					+ "dữ liệu sang rồi tải lên");
		}
		if (!SUPPORTED_VERSIONS.contains(version)) {
			throw new ApiException(ApiErrorCode.IMPORT_FILE_INVALID, "File mẫu phiên bản \"" + version
					+ "\" không còn được hỗ trợ (cần " + TEMPLATE_VERSION + "). Hãy tải file mẫu mới",
					Map.of("templateVersion", version));
		}
	}

	static String templateVersion(XSSFWorkbook workbook) {
		Name name = workbook.getName(VERSION_NAME);
		if (name != null) {
			try {
				CellReference first = new AreaReference(name.getRefersToFormula(), SpreadsheetVersion.EXCEL2007)
						.getFirstCell();
				String version = cellText(workbook.getSheet(first.getSheetName()), first);
				if (version != null) {
					return version;
				}
			} catch (RuntimeException e) {
				// Tên vùng hỏng (#REF!): thử ô mặc định
			}
		}
		return cellText(workbook.getSheet(LISTS_SHEET), new CellReference(VERSION_CELL));
	}

	private static String cellText(Sheet sheet, CellReference reference) {
		if (sheet == null) {
			return null;
		}
		Row row = sheet.getRow(reference.getRow());
		return row == null ? null : CellValues.read(row.getCell(reference.getCol()), false).text();
	}

	// ------------------------------------------------------------------------------------------------ sheet, dòng

	private static List<RawRow> readSheets(XSSFWorkbook workbook, Limits limits) {
		Map<ProductKind, XSSFSheet> sheets = new EnumMap<>(ProductKind.class);
		List<XSSFSheet> others = new ArrayList<>();
		for (int i = 0; i < workbook.getNumberOfSheets(); i++) {
			XSSFSheet sheet = workbook.getSheetAt(i);
			ProductKind kind = kindOf(sheet.getSheetName());
			if (kind == null) {
				others.add(sheet);
			} else if (sheets.putIfAbsent(kind, sheet) != null) {
				throw invalid("File có hai sheet " + sheetName(kind) + " (\"" + sheets.get(kind).getSheetName()
						+ "\" và \"" + sheet.getSheetName() + "\"), hãy gộp lại một sheet");
			}
		}
		List<String> problems = new ArrayList<>();
		for (XSSFSheet sheet : others) {
			ProductKind kind = ignoredDataSheet(sheet);
			if (kind != null) {
				problems.add("Sheet \"" + sheet.getSheetName() + "\" có dữ liệu sản phẩm nhưng không được đọc (chỉ đọc "
						+ "sheet " + BOOK_SHEET + " và " + STATIONERY_SHEET + "); hãy chép các dòng sang sheet "
						+ sheetName(kind) + " rồi xoá sheet này");
			}
		}
		if (sheets.isEmpty() && problems.isEmpty()) {
			throw invalid("File không có sheet " + BOOK_SHEET + " hoặc " + STATIONERY_SHEET
					+ " của mẫu nhập sản phẩm. Hãy tải file mẫu mới");
		}
		Map<ProductKind, ImportHeaders.Layout> layouts = new EnumMap<>(ProductKind.class);
		for (Map.Entry<ProductKind, XSSFSheet> entry : sheets.entrySet()) {
			try {
				layouts.put(entry.getKey(), ImportHeaders.locate(entry.getValue(), entry.getKey()));
			} catch (IllegalArgumentException e) {
				problems.add(e.getMessage());
			}
		}
		if (!problems.isEmpty()) {
			throw new ApiException(ApiErrorCode.IMPORT_FILE_INVALID, String.join("; ", problems),
					Map.of("problems", problems));
		}
		List<RawRow> rows = new ArrayList<>();
		for (ProductKind kind : ProductKind.values()) {
			XSSFSheet sheet = sheets.get(kind);
			if (sheet != null) {
				rows.addAll(readSheet(sheet, kind, layouts.get(kind), limits));
			}
		}
		return rows;
	}

	/** Sheet sách hay văn phòng phẩm theo tên (bỏ dấu, khoảng trắng): "Sach", "Sách", "Văn phòng phẩm"... */
	static ProductKind kindOf(String sheetName) {
		String key = ImportValues.key(sheetName).replace(" ", "");
		if (key.equals("sach")) {
			return ProductKind.BOOK;
		}
		if (key.equals("vanphongpham") || key.equals("vpp")) {
			return ProductKind.STATIONERY;
		}
		return null;
	}

	/**
	 * Sheet có tên khác nhưng chứa dữ liệu sản phẩm, sẽ bị bỏ sót nếu lặng lẽ bỏ qua: bản chép của sheet dữ liệu (Excel
	 * đặt tên "Sach (2)"), hoặc sheet đổi tên mà vẫn có dòng tiêu đề của mẫu. Sheet hướng dẫn, ví dụ, danh mục của mẫu
	 * không tính.
	 *
	 * @return loại sản phẩm của sheet nếu sheet có dòng dữ liệu, ngược lại {@code null}
	 */
	static ProductKind ignoredDataSheet(XSSFSheet sheet) {
		String name = sheet.getSheetName();
		if (name.equals(LISTS_SHEET) || name.equals(ImportTemplates.GUIDE_SHEET)
				|| name.equals(ImportTemplates.EXAMPLE_SHEET)) {
			return null;
		}
		String key = ImportValues.key(name).replace(" ", "");
		ProductKind named = key.startsWith("sach") ? ProductKind.BOOK
				: key.startsWith("vanphongpham") || key.startsWith("vpp") ? ProductKind.STATIONERY : null;
		for (ProductKind kind : ProductKind.values()) {
			ImportHeaders.Layout layout;
			try {
				layout = ImportHeaders.locate(sheet, kind);
			} catch (IllegalArgumentException e) {
				continue;
			}
			return hasValues(sheet, layout.headerRow() + 1) ? kind : null;
		}
		return named != null && hasValues(sheet, 0) ? named : null;
	}

	/** Sheet có ô không trống từ dòng {@code fromRow} (chỉ số từ 0) trở đi, hoặc có ảnh nổi. */
	private static boolean hasValues(XSSFSheet sheet, int fromRow) {
		for (Row row : sheet) {
			if (row.getRowNum() < fromRow) {
				continue;
			}
			for (org.apache.poi.ss.usermodel.Cell cell : row) {
				if (!CellValues.read(cell, false).blank()) {
					return true;
				}
			}
		}
		XSSFDrawing drawing = sheet.getDrawingPatriarch();
		return drawing != null && !drawing.getShapes().isEmpty();
	}

	static String sheetName(ProductKind kind) {
		return kind == ProductKind.BOOK ? BOOK_SHEET : STATIONERY_SHEET;
	}

	/**
	 * Giới hạn cộng dồn qua các sheet: số dòng dữ liệu, số ảnh nổi, tổng dung lượng và số điểm ảnh của các ảnh (mỗi phần
	 * ảnh trong file tính một lần); giữ luôn nội dung các phần ảnh đã đọc để ảnh dán nhiều chỗ chỉ đọc một lần.
	 */
	private static final class Limits {

		final int maxRows;
		final long maxPictureBytes;
		final long maxPictures;
		final Map<String, byte[]> parts = new HashMap<>();
		int rows;
		long pictures;
		long pictureBytes;
		long pixels;

		Limits(int maxRows, long maxPictureBytes, int maxImagesPerProduct) {
			this.maxRows = maxRows;
			this.maxPictureBytes = maxPictureBytes;
			this.maxPictures = (long) maxRows * Math.max(1, maxImagesPerProduct);
		}

		void countPlaced() {
			pictures++;
			if (pictures > maxPictures) {
				throw new ApiException(ApiErrorCode.IMPORT_FILE_INVALID, "File có hơn " + thousands(maxPictures)
						+ " ảnh ở vùng dữ liệu; hãy xoá bớt ảnh hoặc chia thành nhiều file",
						Map.of("maxPictures", maxPictures));
			}
		}

		void countRow() {
			rows++;
			if (rows > maxRows) {
				throw new ApiException(ApiErrorCode.IMPORT_FILE_INVALID, "File có hơn " + thousands(maxRows)
						+ " dòng dữ liệu; mỗi lần chỉ nhập tối đa " + thousands(maxRows)
						+ " dòng, hãy chia thành nhiều file", Map.of("maxRows", maxRows));
			}
		}

		void countPicture(byte[] data) {
			pictureBytes += data.length;
			if (pictureBytes > MAX_TOTAL_PICTURE_BYTES) {
				throw invalid("Ảnh trong file quá nặng (tổng hơn " + ImportPictures.megabytes(MAX_TOTAL_PICTURE_BYTES)
						+ "); hãy nén ảnh hoặc chia thành nhiều file");
			}
			long size = headerPixels(data);
			if (size <= ImportPictures.MAX_PIXELS) {
				// Ảnh lớn hơn 40 megapixel bị từ chối mà không giải mã nên không tính
				pixels += size;
			}
			if (pixels > MAX_TOTAL_PIXELS) {
				throw invalid("Ảnh trong file quá lớn (tổng hơn " + thousands(MAX_TOTAL_PIXELS / 1_000_000)
						+ " megapixel); hãy thu nhỏ ảnh hoặc chia thành nhiều file");
			}
		}

		private static long headerPixels(byte[] data) {
			try {
				return ImageFormats.dimensions(data).map(ImageFormats.Dimensions::pixels).orElse(0L);
			} catch (RuntimeException e) {
				return 0;
			}
		}
	}

	private static List<RawRow> readSheet(XSSFSheet sheet, ProductKind kind, ImportHeaders.Layout layout,
			Limits limits) {
		Map<Integer, Builder> rows = new TreeMap<>();
		List<ProductImportColumn> columns = ProductImportColumn.of(kind);
		ProductImportColumn imageColumn = imageColumn(kind);
		for (Row row : sheet) {
			if (row.getRowNum() <= layout.headerRow()) {
				continue;
			}
			Builder builder = new Builder(row.getRowNum());
			for (ProductImportColumn column : columns) {
				Integer index = layout.column(column);
				if (index == null) {
					continue;
				}
				CellRead value = CellValues.read(row.getCell(index), isCode(column));
				if (value.blank()) {
					continue;
				}
				if (column == imageColumn && value.error() == null) {
					// Chữ trong ô Ảnh (ghi chú, tên file...) không phải ảnh: bỏ qua
					continue;
				}
				builder.cells.put(column, value);
				if (value.error() != null) {
					builder.error(column.key(), value.error());
				}
			}
			if (!builder.cells.isEmpty()) {
				rows.put(row.getRowNum(), builder);
				limits.countRow();
			}
		}
		markMergedCells(sheet, layout, rows, limits);
		attachPictures(sheet, kind, layout, rows, limits);
		String sheetName = sheetName(kind);
		return rows.values().stream().map(builder -> builder.build(sheetName, kind)).toList();
	}

	/** Số có dấu chấm phân cách hàng nghìn: 1.000. */
	static String thousands(long value) {
		return String.format(Locale.ROOT, "%,d", value).replace(',', '.');
	}

	/** Ô gộp trong vùng dữ liệu làm lệch dòng, cột: báo lỗi ở mọi dòng của vùng gộp. */
	private static void markMergedCells(XSSFSheet sheet, ImportHeaders.Layout layout, Map<Integer, Builder> rows,
			Limits limits) {
		for (CellRangeAddress region : sheet.getMergedRegions()) {
			if (region.getLastRow() <= layout.headerRow() || !touchesColumns(region, layout)) {
				continue;
			}
			int first = Math.max(region.getFirstRow(), layout.headerRow() + 1);
			if (region.getLastRow() - first + 1 > limits.maxRows) {
				throw invalid("Sheet " + sheet.getSheetName() + " có vùng ô gộp " + region.formatAsString()
						+ " quá lớn trong vùng dữ liệu; hãy bỏ gộp ô");
			}
			for (int r = first; r <= region.getLastRow(); r++) {
				Builder builder = rows.get(r);
				if (builder == null) {
					builder = new Builder(r);
					rows.put(r, builder);
					limits.countRow();
				}
				builder.error(ProductImportColumn.ROW_KEY, "Ô gộp " + region.formatAsString()
						+ " trong vùng dữ liệu: hãy bỏ gộp ô (Merge & Center > Unmerge Cells)");
			}
		}
	}

	private static boolean touchesColumns(CellRangeAddress region, ImportHeaders.Layout layout) {
		return layout.columns().values().stream()
				.anyMatch(column -> column >= region.getFirstColumn() && column <= region.getLastColumn());
	}

	private static void attachPictures(XSSFSheet sheet, ProductKind kind, ImportHeaders.Layout layout,
			Map<Integer, Builder> rows, Limits limits) {
		SheetPictures pictures = new SheetPictures(sheet);
		List<SheetPictures.Placed> placed = new ArrayList<>(pictures.pictures());
		placed.sort(SheetPictures.LEFT_TO_RIGHT);
		Integer imageColumn = layout.column(imageColumn(kind));
		for (SheetPictures.Placed picture : placed) {
			int r = pictures.rowAt(picture.centreY());
			if (r <= layout.headerRow()) {
				// Ảnh ở dòng tiêu đề (logo, hướng dẫn...): không thuộc dòng dữ liệu nào
				continue;
			}
			Builder builder = rows.get(r);
			if (builder == null) {
				builder = new Builder(r);
				rows.put(r, builder);
				limits.countRow();
			}
			limits.countPlaced();
			String error = null;
			if (imageColumn == null) {
				error = "Sheet không có cột \"" + imageColumn(kind).header() + "\"; hãy thêm cột này và dán ảnh vào đó";
			} else {
				int column = pictures.columnAt(picture.centreX());
				if (column != imageColumn) {
					error = "Ảnh nằm ngoài cột \"" + imageColumn(kind).header() + "\" (tâm ảnh ở cột "
							+ CellReference.convertNumToColString(column) + "); hãy kéo ảnh vào ô cột "
							+ CellReference.convertNumToColString(imageColumn);
				}
			}
			builder.pictures.add(picture(picture, error, limits));
		}
	}

	/**
	 * Đọc nội dung một ảnh; ảnh quá nặng không đọc ra (chỉ báo lỗi), để không giữ cả trăm MB trong bộ nhớ. Mỗi phần ảnh
	 * trong file chỉ đọc một lần: các ảnh nổi dùng chung phần đó dùng chung mảng byte.
	 */
	private static Picture picture(SheetPictures.Placed placed, String error, Limits limits) {
		XSSFPictureData data = placed.picture().getPictureData();
		if (data == null) {
			return new Picture(null, null, 0, placed.centreX(),
					"Ảnh liên kết tới file bên ngoài; hãy chèn ảnh vào file (Insert > Pictures > Place over Cells)", null);
		}
		String extension = data.suggestFileExtension();
		String part = data.getPackagePart().getPartName().getName();
		byte[] bytes = limits.parts.get(part);
		if (bytes == null) {
			long size = data.getPackagePart().getSize();
			if (size > limits.maxPictureBytes) {
				return new Picture(null, extension, size, placed.centreX(),
						error != null ? error : ImportPictures.tooLarge(size, limits.maxPictureBytes), part);
			}
			bytes = data.getData();
			if (bytes.length > limits.maxPictureBytes) {
				return new Picture(null, extension, bytes.length, placed.centreX(),
						error != null ? error : ImportPictures.tooLarge(bytes.length, limits.maxPictureBytes), part);
			}
			limits.countPicture(bytes);
			limits.parts.put(part, bytes);
		}
		return new Picture(bytes, extension, bytes.length, placed.centreX(), error, part);
	}

	static ProductImportColumn imageColumn(ProductKind kind) {
		return kind == ProductKind.BOOK ? ProductImportColumn.BOOK_IMAGES : ProductImportColumn.STATIONERY_IMAGES;
	}

	static boolean isCode(ProductImportColumn column) {
		return column == ProductImportColumn.BOOK_ISBN || column == ProductImportColumn.BOOK_BARCODE
				|| column == ProductImportColumn.STATIONERY_BARCODE;
	}

	private static final class Builder {

		private final int rowIndex;
		private final Map<ProductImportColumn, CellRead> cells = new EnumMap<>(ProductImportColumn.class);
		private final Map<String, List<String>> errors = new LinkedHashMap<>();
		private final List<Picture> pictures = new ArrayList<>();

		Builder(int rowIndex) {
			this.rowIndex = rowIndex;
		}

		void error(String key, String message) {
			List<String> messages = errors.computeIfAbsent(key, k -> new ArrayList<>());
			if (!messages.contains(message)) {
				messages.add(message);
			}
		}

		RawRow build(String sheet, ProductKind kind) {
			return new RawRow(sheet, kind, rowIndex + 1, cells, errors, pictures);
		}
	}
}
