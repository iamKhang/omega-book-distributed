package com.omegabook.server.catalog.imports;

import java.awt.Color;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

import javax.imageio.ImageIO;

import org.apache.poi.ss.usermodel.BorderStyle;
import org.apache.poi.ss.usermodel.ClientAnchor;
import org.apache.poi.ss.usermodel.DataValidation;
import org.apache.poi.ss.usermodel.DataValidationHelper;
import org.apache.poi.ss.usermodel.FillPatternType;
import org.apache.poi.ss.usermodel.HorizontalAlignment;
import org.apache.poi.ss.usermodel.Name;
import org.apache.poi.ss.usermodel.VerticalAlignment;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.util.CellRangeAddressList;
import org.apache.poi.ss.util.CellReference;
import org.apache.poi.util.Units;
import org.apache.poi.xssf.usermodel.XSSFCell;
import org.apache.poi.xssf.usermodel.XSSFCellStyle;
import org.apache.poi.xssf.usermodel.XSSFClientAnchor;
import org.apache.poi.xssf.usermodel.XSSFComment;
import org.apache.poi.xssf.usermodel.XSSFDrawing;
import org.apache.poi.xssf.usermodel.XSSFFont;
import org.apache.poi.xssf.usermodel.XSSFRichTextString;
import org.apache.poi.xssf.usermodel.XSSFRow;
import org.apache.poi.xssf.usermodel.XSSFSheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

import com.omegabook.common.enums.BookCategory;
import com.omegabook.common.enums.BookOrigin;
import com.omegabook.common.enums.ProductImportColumn;
import com.omegabook.common.enums.ProductKind;
import com.omegabook.common.enums.StationeryType;
import com.omegabook.server.domain.Brand;

/**
 * Sinh file mẫu nhập sản phẩm và file lỗi (cùng một khuôn, nên file lỗi sửa xong tải lên lại được). Các danh sách
 * chọn lấy từ enum và danh sách thương hiệu hiện có, nằm trong sheet ẩn {@code DanhMuc} cùng ô phiên bản mẫu.
 */
final class ImportTemplates {

	static final String GUIDE_SHEET = "HuongDan";
	static final String EXAMPLE_SHEET = "ViDu";
	/** Tiêu đề cột lỗi thêm vào cuối mỗi sheet của file lỗi. */
	static final String ERROR_HEADER = "Lỗi";
	/** Số dòng dữ liệu có danh sách chọn, định dạng Text (bằng giới hạn số dòng mỗi file). */
	static final int DATA_ROWS = 1000;
	/** Chiều cao dòng dữ liệu (đủ chỗ dán ảnh). */
	static final float DATA_ROW_HEIGHT = 80f;
	private static final float HEADER_ROW_HEIGHT = 32f;
	/** Ảnh trong file lỗi, file ví dụ: cao 64pt, cách mép ô 8pt, cách nhau 6px. */
	private static final float PICTURE_HEIGHT = 64f;
	private static final float PICTURE_MARGIN = 8f;
	private static final int PICTURE_GAP_PIXELS = 6;

	/** Tên vùng của các danh sách chọn. */
	static final String LIST_CATEGORY = "DM_TheLoai";
	static final String LIST_ORIGIN = "DM_NguonGoc";
	static final String LIST_COVER = "DM_LoaiBia";
	static final String LIST_LANGUAGE = "DM_NgonNgu";
	static final String LIST_STATIONERY_TYPE = "DM_LoaiVPP";
	static final String LIST_BRAND = "DM_ThuongHieu";
	static final String LIST_VAT = "DM_VAT";

	static final List<String> COVERS = List.of("Bìa mềm", "Bìa cứng");
	static final List<String> LANGUAGES = List.of("Tiếng Việt", "Tiếng Anh", "Tiếng Trung", "Tiếng Nhật",
			"Tiếng Hàn", "Tiếng Pháp", "Tiếng Đức", "Song ngữ Anh - Việt");

	/**
	 * Giá trị ghi lại dạng ô số: số nguyên viết liền. Có dấu chấm thì giữ dạng chữ, vì "120.000" là giá viết có dấu
	 * phân cách hàng nghìn (ghi thành số sẽ thành 120). Riêng trọng lượng nhận phần lẻ ("12.5" là 12,5 gam).
	 */
	private static final Pattern PLAIN_INTEGER = Pattern.compile("-?\\d{1,15}");
	private static final Pattern PLAIN_DECIMAL = Pattern.compile("-?\\d{1,15}(\\.\\d+)?");

	/** Một dòng của file lỗi. */
	record ErrorRow(int rowNumber, Map<String, String> cells, String message, List<PictureData> pictures) {
	}

	/** Một ảnh chèn lại vào file lỗi; {@code width}, {@code height} bằng 0 nếu không biết. */
	record PictureData(byte[] data, int pictureType, int width, int height) {
	}

	private ImportTemplates() {
	}

	// ------------------------------------------------------------------------------------------------ file mẫu

	/** File mẫu: HuongDan, Sach, VanPhongPham, ViDu, DanhMuc (ẩn). */
	static byte[] template(List<Brand> brands) {
		try (XSSFWorkbook workbook = new XSSFWorkbook()) {
			Styles styles = new Styles(workbook);
			guideSheet(workbook, styles);
			for (ProductKind kind : ProductKind.values()) {
				dataSheet(workbook, styles, kind, false);
			}
			exampleSheet(workbook, styles, brands);
			listsSheet(workbook, styles, brands);
			workbook.setActiveSheet(0);
			workbook.setSelectedTab(0);
			return bytes(workbook);
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	// ------------------------------------------------------------------------------------------------ file lỗi

	/**
	 * File lỗi: cùng khuôn với file mẫu (không có sheet ví dụ), chỉ các dòng lỗi, ảnh gốc chèn lại vào ô Ảnh, thêm
	 * cột "Lỗi".
	 */
	static byte[] errors(List<Brand> brands, Map<ProductKind, List<ErrorRow>> rows) {
		try (XSSFWorkbook workbook = new XSSFWorkbook()) {
			Styles styles = new Styles(workbook);
			guideSheet(workbook, styles);
			int firstWithRows = -1;
			for (ProductKind kind : ProductKind.values()) {
				XSSFSheet sheet = dataSheet(workbook, styles, kind, true);
				List<ErrorRow> kindRows = rows.getOrDefault(kind, List.of());
				if (!kindRows.isEmpty() && firstWithRows < 0) {
					firstWithRows = workbook.getSheetIndex(sheet);
				}
				writeRows(workbook, sheet, styles, kind, kindRows);
			}
			listsSheet(workbook, styles, brands);
			int active = firstWithRows < 0 ? 0 : firstWithRows;
			workbook.setActiveSheet(active);
			workbook.setSelectedTab(active);
			return bytes(workbook);
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	private static void writeRows(XSSFWorkbook workbook, XSSFSheet sheet, Styles styles, ProductKind kind,
			List<ErrorRow> rows) {
		List<ProductImportColumn> columns = ProductImportColumn.of(kind);
		int errorColumn = columns.size();
		ProductImportColumn imageColumn = ImportWorkbookReader.imageColumn(kind);
		int imageIndex = columns.indexOf(imageColumn);
		int maxPictures = rows.stream().mapToInt(row -> row.pictures().size()).max().orElse(0);
		if (maxPictures > 1) {
			// Đủ rộng cho mọi ảnh của dòng nhiều ảnh nhất (ảnh nằm trọn trong ô, tâm ảnh trong cột Ảnh)
			int pixels = maxPictures * (pictureWidthPixels(1, 1) + PICTURE_GAP_PIXELS) + PICTURE_GAP_PIXELS;
			sheet.setColumnWidth(imageIndex, Math.min(255 * 256, Math.max(sheet.getColumnWidth(imageIndex),
					(int) Math.ceil(pixels / 7.0017) * 256)));
		}
		XSSFDrawing drawing = sheet.createDrawingPatriarch();
		int r = 1;
		for (ErrorRow row : rows) {
			XSSFRow sheetRow = sheet.createRow(r);
			sheetRow.setHeightInPoints(DATA_ROW_HEIGHT);
			for (int c = 0; c < columns.size(); c++) {
				ProductImportColumn column = columns.get(c);
				if (column == imageColumn) {
					continue;
				}
				String value = row.cells().get(column.key());
				if (value == null) {
					continue;
				}
				XSSFCell cell = sheetRow.createCell(c);
				if (ImportWorkbookReader.isCode(column)) {
					cell.setCellStyle(styles.text);
					cell.setCellValue(value);
				} else if (writeAsNumber(column, value)) {
					cell.setCellValue(Double.parseDouble(value));
				} else {
					cell.setCellValue(value);
				}
			}
			XSSFCell error = sheetRow.createCell(errorColumn);
			error.setCellStyle(styles.error);
			error.setCellValue(row.message());
			placePictures(workbook, sheet, drawing, r, imageIndex, row.pictures());
			r++;
		}
	}

	/** Cột kiểu số và giá trị ghi thành ô số được mà không đổi nghĩa khi đọc lại. */
	private static boolean writeAsNumber(ProductImportColumn column, String value) {
		if (!numeric(column)) {
			return false;
		}
		Pattern pattern = column == ProductImportColumn.STATIONERY_WEIGHT ? PLAIN_DECIMAL : PLAIN_INTEGER;
		return pattern.matcher(value).matches();
	}

	private static boolean numeric(ProductImportColumn column) {
		return switch (column) {
		case BOOK_PUBLISH_YEAR, BOOK_PAGES, BOOK_PRICE, BOOK_VAT, STATIONERY_WEIGHT, STATIONERY_PRICE,
				STATIONERY_VAT -> true;
		default -> false;
		};
	}

	/** Đặt các ảnh cạnh nhau trong ô (cùng dòng, cùng cột), trái sang phải theo thứ tự (ảnh đầu là ảnh chính). */
	private static void placePictures(XSSFWorkbook workbook, XSSFSheet sheet, XSSFDrawing drawing, int row,
			int column, List<PictureData> pictures) {
		long columnEmu = (long) (sheet.getColumnWidthInPixels(column) * Units.EMU_PER_PIXEL);
		long x = (long) PICTURE_GAP_PIXELS * Units.EMU_PER_PIXEL;
		long top = (long) (PICTURE_MARGIN * Units.EMU_PER_POINT);
		long height = (long) (PICTURE_HEIGHT * Units.EMU_PER_POINT);
		for (PictureData picture : pictures) {
			long width = (long) pictureWidthPixels(picture.width(), picture.height()) * Units.EMU_PER_PIXEL;
			if (x + width > columnEmu) {
				// Ô không đủ rộng: thu nhỏ ảnh còn lại để tâm ảnh vẫn nằm trong cột Ảnh
				width = Math.max(Units.EMU_PER_PIXEL, columnEmu - x - Units.EMU_PER_PIXEL);
			}
			int index = workbook.addPicture(picture.data(), picture.pictureType());
			XSSFClientAnchor anchor = new XSSFClientAnchor((int) x, (int) top, (int) (x + width),
					(int) (top + height), column, row, column, row);
			anchor.setAnchorType(ClientAnchor.AnchorType.MOVE_AND_RESIZE);
			drawing.createPicture(anchor, index);
			x += width + (long) PICTURE_GAP_PIXELS * Units.EMU_PER_PIXEL;
		}
	}

	/** Chiều rộng (pixel) của ảnh cao {@link #PICTURE_HEIGHT} theo đúng tỉ lệ; không biết kích thước thì vuông. */
	private static int pictureWidthPixels(int width, int height) {
		double heightPixels = PICTURE_HEIGHT * Units.PIXEL_DPI / Units.POINT_DPI;
		if (width <= 0 || height <= 0) {
			return (int) Math.round(heightPixels);
		}
		return (int) Math.max(8, Math.min(heightPixels * 3, Math.round(heightPixels * width / height)));
	}

	/** Kiểu ảnh của POI theo kiểu MIME đã nhận, hoặc theo đuôi ảnh gốc trong file Excel; -1 nếu không chèn được. */
	static int pictureType(String contentType, String extension) {
		if (contentType != null) {
			switch (contentType) {
			case "image/jpeg":
				return Workbook.PICTURE_TYPE_JPEG;
			case "image/png":
				return Workbook.PICTURE_TYPE_PNG;
			case "image/gif":
				return XSSFWorkbook.PICTURE_TYPE_GIF;
			default:
				break;
			}
		}
		if (extension == null) {
			return -1;
		}
		return switch (extension.toLowerCase(Locale.ROOT)) {
		case "jpeg", "jpg" -> Workbook.PICTURE_TYPE_JPEG;
		case "png" -> Workbook.PICTURE_TYPE_PNG;
		case "gif" -> XSSFWorkbook.PICTURE_TYPE_GIF;
		case "emf" -> Workbook.PICTURE_TYPE_EMF;
		case "wmf" -> Workbook.PICTURE_TYPE_WMF;
		case "pict" -> Workbook.PICTURE_TYPE_PICT;
		case "dib", "bmp" -> Workbook.PICTURE_TYPE_DIB;
		case "tiff", "tif" -> XSSFWorkbook.PICTURE_TYPE_TIFF;
		case "eps" -> XSSFWorkbook.PICTURE_TYPE_EPS;
		case "wpg" -> XSSFWorkbook.PICTURE_TYPE_WPG;
		default -> -1;
		};
	}

	// ------------------------------------------------------------------------------------------------ các sheet

	private static void guideSheet(XSSFWorkbook workbook, Styles styles) {
		XSSFSheet sheet = workbook.createSheet(GUIDE_SHEET);
		sheet.setColumnWidth(0, 130 * 256);
		List<String[]> lines = new ArrayList<>();
		lines.add(new String[] { "title", "Hướng dẫn nhập sản phẩm từ Excel" });
		lines.add(new String[] { "", "Mỗi dòng của sheet Sach là một cuốn sách, mỗi dòng của sheet VanPhongPham là một "
				+ "sản phẩm văn phòng phẩm. Sheet ViDu có dòng mẫu để tham khảo (không được đọc khi nhập)." });
		lines.add(new String[] { "", "Chức năng nhập chỉ THÊM sản phẩm mới. Dòng có ISBN hoặc mã vạch trùng sản phẩm "
				+ "đã có được bỏ qua (ghi \"Đã có SPxxxx\"); muốn sửa sản phẩm có sẵn thì sửa ở màn hình Sản phẩm." });
		lines.add(new String[] { "", "Không có cột tồn kho, giá vốn: sản phẩm mới có tồn 0 ở mọi cửa hàng; hàng về thì "
				+ "lập phiếu nhập kho như thường lệ." });
		lines.add(new String[] { "head", "Cách điền" });
		lines.add(new String[] { "", "- Cột có dấu * là bắt buộc. Rê chuột vào ô tiêu đề để xem ghi chú cách điền." });
		lines.add(new String[] { "", "- Có thể đổi chỗ, chèn thêm cột: chương trình tìm cột theo tiêu đề. Đừng sửa chữ "
				+ "trong ô tiêu đề và đừng đổi tên sheet." });
		lines.add(new String[] { "", "- ISBN, mã vạch: định dạng ô là Text để không mất số 0 ở đầu. Sách phải có ISBN "
				+ "hoặc mã vạch; ISBN-10 được tự đổi sang ISBN-13." });
		lines.add(new String[] { "", "- Thể loại, nguồn gốc, loại bìa, loại văn phòng phẩm, thương hiệu, VAT: chọn trong "
				+ "danh sách của ô. Thương hiệu mới phải thêm ở màn hình Thương hiệu trước rồi tải lại file mẫu." });
		lines.add(new String[] { "", "- Giá là số nguyên đồng, đã gồm VAT (gõ 120000 hoặc 120.000 đều được)." });
		lines.add(new String[] { "", "- Không gộp ô (Merge) trong vùng dữ liệu. Dòng để trống hoàn toàn được bỏ qua." });
		lines.add(new String[] { "head", "Ảnh sản phẩm" });
		lines.add(new String[] { "", "- Dán ảnh nổi (Insert > Pictures > Place over Cells, hoặc dán ảnh vào sheet) rồi "
				+ "kéo ảnh vào ô cột Ảnh của dòng sản phẩm. Ảnh thuộc dòng chứa TÂM ảnh." });
		lines.add(new String[] { "", "- Nhiều ảnh trên một dòng: ảnh bên trái nhất là ảnh chính. Tối đa 10 ảnh mỗi sản "
				+ "phẩm, mỗi ảnh JPEG, PNG hoặc GIF tối đa 5 MB và 40 triệu điểm ảnh. Ảnh lớn hơn 1.600 px được thu "
				+ "nhỏ tự động." });
		lines.add(new String[] { "", "- Ảnh \"đặt trong ô\" (Place in Cell, ô hiện #VALUE! ở Excel cũ) chưa đọc được: "
				+ "chuột phải vào ảnh, chọn Picture in Cell > Place over Cells (Ảnh trong ô > Đặt trên các ô)." });
		lines.add(new String[] { "", "- WPS: ảnh chèn bằng hàm DISPIMG chưa đọc được: chuột phải vào ảnh, chọn chuyển "
				+ "thành ảnh nổi (Convert to Floating Picture) rồi lưu dạng .xlsx." });
		lines.add(new String[] { "head", "Giới hạn và các bước" });
		lines.add(new String[] { "", "- Chỉ nhận file .xlsx, tối đa 1.000 dòng dữ liệu và 50 MB mỗi file." });
		lines.add(new String[] { "", "- Sau khi tải lên, chương trình hiện kết quả kiểm tra từng dòng (Thêm mới, Bỏ qua, "
				+ "Lỗi) và chưa ghi gì. Bấm \"Nhập N dòng hợp lệ\" để thêm các dòng hợp lệ; các dòng lỗi được lưu "
				+ "ra file lỗi (có cột \"Lỗi\" ghi lí do) để sửa rồi nhập lại." });
		lines.add(new String[] { "", "- Kết quả kiểm tra giữ trong 24 giờ; quá hạn thì tải file lên lại." });
		int r = 0;
		for (String[] line : lines) {
			XSSFCell cell = sheet.createRow(r++).createCell(0);
			cell.setCellValue(line[1]);
			cell.setCellStyle(switch (line[0]) {
			case "title" -> styles.title;
			case "head" -> styles.bold;
			default -> styles.wrap;
			});
		}
	}

	/** Sheet dữ liệu: tiêu đề có ghi chú, độ rộng cột, định dạng Text cho mã, danh sách chọn. */
	private static XSSFSheet dataSheet(XSSFWorkbook workbook, Styles styles, ProductKind kind,
			boolean errorColumn) {
		XSSFSheet sheet = workbook.createSheet(ImportWorkbookReader.sheetName(kind));
		sheet.setDefaultRowHeightInPoints(DATA_ROW_HEIGHT);
		List<ProductImportColumn> columns = ProductImportColumn.of(kind);
		writeHeader(workbook, sheet, styles, 0, columns, true);
		if (errorColumn) {
			XSSFCell cell = sheet.getRow(0).createCell(columns.size());
			cell.setCellValue(ERROR_HEADER);
			cell.setCellStyle(styles.errorHeader);
			sheet.setColumnWidth(columns.size(), 80 * 256);
		}
		for (int c = 0; c < columns.size(); c++) {
			if (ImportWorkbookReader.isCode(columns.get(c))) {
				sheet.setDefaultColumnStyle(c, styles.text);
			}
		}
		sheet.createFreezePane(0, 1);
		Map<ProductImportColumn, String> lists = new EnumMap<>(ProductImportColumn.class);
		lists.put(ProductImportColumn.BOOK_COVER, LIST_COVER);
		lists.put(ProductImportColumn.BOOK_LANGUAGE, LIST_LANGUAGE);
		lists.put(ProductImportColumn.BOOK_ORIGIN, LIST_ORIGIN);
		lists.put(ProductImportColumn.BOOK_CATEGORY, LIST_CATEGORY);
		lists.put(ProductImportColumn.BOOK_VAT, LIST_VAT);
		lists.put(ProductImportColumn.STATIONERY_TYPE, LIST_STATIONERY_TYPE);
		lists.put(ProductImportColumn.STATIONERY_BRAND, LIST_BRAND);
		lists.put(ProductImportColumn.STATIONERY_VAT, LIST_VAT);
		DataValidationHelper helper = sheet.getDataValidationHelper();
		for (int c = 0; c < columns.size(); c++) {
			String list = lists.get(columns.get(c));
			if (list == null) {
				continue;
			}
			DataValidation validation = helper.createValidation(helper.createFormulaListConstraint(list),
					new CellRangeAddressList(1, DATA_ROWS, c, c));
			validation.setSuppressDropDownArrow(true);
			if (columns.get(c) == ProductImportColumn.BOOK_LANGUAGE) {
				// Ngôn ngữ chỉ là gợi ý: gõ tự do được
				validation.setShowErrorBox(false);
			} else {
				validation.setShowErrorBox(true);
				validation.setErrorStyle(DataValidation.ErrorStyle.STOP);
				validation.createErrorBox("Giá trị không có trong danh sách", "Hãy chọn một giá trị trong danh sách");
			}
			sheet.addValidationData(validation);
		}
		return sheet;
	}

	private static void writeHeader(XSSFWorkbook workbook, XSSFSheet sheet, Styles styles, int rowIndex,
			List<ProductImportColumn> columns, boolean comments) {
		XSSFRow header = sheet.createRow(rowIndex);
		header.setHeightInPoints(HEADER_ROW_HEIGHT);
		XSSFDrawing drawing = comments ? sheet.createDrawingPatriarch() : null;
		for (int c = 0; c < columns.size(); c++) {
			ProductImportColumn column = columns.get(c);
			XSSFCell cell = header.createCell(c);
			cell.setCellValue(column.templateHeader());
			cell.setCellStyle(column.required() ? styles.requiredHeader : styles.header);
			sheet.setColumnWidth(c, width(column) * 256);
			if (drawing != null) {
				String note = (column.required() ? "Bắt buộc." : "Không bắt buộc.")
						+ (column.note() == null ? "" : " " + column.note());
				XSSFClientAnchor anchor = workbook.getCreationHelper().createClientAnchor();
				anchor.setCol1(c);
				anchor.setRow1(rowIndex);
				anchor.setCol2(c + 3);
				anchor.setRow2(rowIndex + 3);
				XSSFComment comment = drawing.createCellComment(anchor);
				comment.setString(new XSSFRichTextString(note));
				comment.setAuthor("Omega Book");
				cell.setCellComment(comment);
			}
		}
	}

	private static int width(ProductImportColumn column) {
		return switch (column) {
		case BOOK_NAME, STATIONERY_NAME, BOOK_DESCRIPTION -> 40;
		case BOOK_AUTHOR, BOOK_PUBLISHER, BOOK_TRANSLATOR, BOOK_CATEGORY, STATIONERY_TYPE -> 24;
		case STATIONERY_BRAND -> 30;
		case BOOK_ISBN, BOOK_BARCODE, STATIONERY_BARCODE -> 18;
		case BOOK_IMAGES, STATIONERY_IMAGES -> 30;
		default -> 14;
		};
	}

	/** Sheet ví dụ: hai dòng sách, hai dòng văn phòng phẩm, có ảnh (không được đọc khi nhập). */
	private static void exampleSheet(XSSFWorkbook workbook, Styles styles, List<Brand> brands) {
		XSSFSheet sheet = workbook.createSheet(EXAMPLE_SHEET);
		sheet.setDefaultRowHeightInPoints(DATA_ROW_HEIGHT);
		XSSFDrawing drawing = sheet.createDrawingPatriarch();
		String brand = brands.isEmpty() ? "TH0001 - Thiên Long" : brandLabel(brands.get(0));

		List<ProductImportColumn> books = ProductImportColumn.of(ProductKind.BOOK);
		writeHeader(workbook, sheet, styles, 0, books, false);
		exampleRow(workbook, sheet, drawing, styles, 1, books, Map.ofEntries(Map.entry("isbn", "9786041234567"),
				Map.entry("name", "Dế Mèn phiêu lưu ký"), Map.entry("author", "Tô Hoài"),
				Map.entry("publisher", "NXB Kim Đồng"), Map.entry("publishYear", "2020"),
				Map.entry("pageQuantity", "144"), Map.entry("cover", "Bìa mềm"), Map.entry("language", "Tiếng Việt"),
				Map.entry("description", "Truyện đồng thoại cho thiếu nhi"),
				Map.entry("origin", BookOrigin.LOCAL.displayName()),
				Map.entry("category", BookCategory.CHILDRENS_BOOK.displayName()), Map.entry("price", "45000"),
				Map.entry("vat", "5")), 1);
		exampleRow(workbook, sheet, drawing, styles, 2, books, Map.ofEntries(Map.entry("isbn", "0-306-40615-2"),
				Map.entry("barcode", "9780306406157"), Map.entry("name", "The Little Prince"),
				Map.entry("author", "Antoine de Saint-Exupéry"), Map.entry("publisher", "Mariner Books"),
				Map.entry("publishYear", "2000"), Map.entry("pageQuantity", "96"), Map.entry("cover", "Bìa cứng"),
				Map.entry("language", "Tiếng Anh"), Map.entry("origin", BookOrigin.FOREIGN.displayName()),
				Map.entry("category", BookCategory.LITERATURE.displayName()), Map.entry("price", "250000"),
				Map.entry("vat", "5")), 2);

		List<ProductImportColumn> stationery = ProductImportColumn.of(ProductKind.STATIONERY);
		writeHeader(workbook, sheet, styles, 4, stationery, false);
		exampleRow(workbook, sheet, drawing, styles, 5, stationery, Map.ofEntries(
				Map.entry("barcode", "8935001800019"), Map.entry("name", "Bút bi TL-027 xanh"),
				Map.entry("type", StationeryType.PEN.displayName()), Map.entry("brand", brand),
				Map.entry("color", "Xanh"), Map.entry("material", "Nhựa"), Map.entry("origin", "Việt Nam"),
				Map.entry("weight", "10"), Map.entry("price", "5000"), Map.entry("vat", "10")), 1);
		exampleRow(workbook, sheet, drawing, styles, 6, stationery, Map.ofEntries(
				Map.entry("name", "Vở kẻ ngang 200 trang"),
				Map.entry("type", StationeryType.PAPER_PRODUCTS.displayName()), Map.entry("brand", brand),
				Map.entry("color", "Trắng"), Map.entry("material", "Giấy"), Map.entry("origin", "Việt Nam"),
				Map.entry("weight", "250"), Map.entry("price", "18000"), Map.entry("vat", "10")), 1);
	}

	private static void exampleRow(XSSFWorkbook workbook, XSSFSheet sheet, XSSFDrawing drawing, Styles styles,
			int rowIndex, List<ProductImportColumn> columns, Map<String, String> values, int pictures) {
		XSSFRow row = sheet.createRow(rowIndex);
		row.setHeightInPoints(DATA_ROW_HEIGHT);
		int imageColumn = -1;
		for (int c = 0; c < columns.size(); c++) {
			ProductImportColumn column = columns.get(c);
			if (column == ProductImportColumn.BOOK_IMAGES || column == ProductImportColumn.STATIONERY_IMAGES) {
				imageColumn = c;
				continue;
			}
			String value = values.get(column.key());
			if (value == null) {
				continue;
			}
			XSSFCell cell = row.createCell(c);
			if (ImportWorkbookReader.isCode(column)) {
				cell.setCellStyle(styles.text);
				cell.setCellValue(value);
			} else if (writeAsNumber(column, value)) {
				cell.setCellValue(Double.parseDouble(value));
			} else {
				cell.setCellValue(value);
			}
		}
		List<PictureData> data = new ArrayList<>();
		for (int i = 0; i < pictures; i++) {
			data.add(new PictureData(samplePicture(rowIndex * 7 + i), Workbook.PICTURE_TYPE_PNG, 90, 120));
		}
		placePictures(workbook, sheet, drawing, rowIndex, imageColumn, data);
	}

	/** Ảnh mẫu nhỏ vẽ bằng code (bìa sách giả: nền chuyển màu và vài khối, không có chữ). */
	static byte[] samplePicture(int seed) {
		BufferedImage image = new BufferedImage(90, 120, BufferedImage.TYPE_INT_RGB);
		Graphics2D g = image.createGraphics();
		try {
			g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
			float hue = (seed * 0.137f) % 1f;
			g.setPaint(new GradientPaint(0, 0, Color.getHSBColor(hue, 0.55f, 0.95f), 90, 120,
					Color.getHSBColor(hue, 0.75f, 0.6f)));
			g.fillRect(0, 0, 90, 120);
			g.setColor(new Color(255, 255, 255, 200));
			g.fillRect(12, 18, 66, 10);
			g.fillRect(12, 34, 44, 6);
			g.setColor(Color.getHSBColor((hue + 0.5f) % 1f, 0.6f, 0.9f));
			g.fillOval(25, 55, 40, 40);
		} finally {
			g.dispose();
		}
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		try {
			ImageIO.write(image, "png", out);
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
		return out.toByteArray();
	}

	/** Sheet ẩn DanhMuc: các danh sách chọn (tên vùng) và ô phiên bản mẫu. */
	private static void listsSheet(XSSFWorkbook workbook, Styles styles, List<Brand> brands) {
		XSSFSheet sheet = workbook.createSheet(ImportWorkbookReader.LISTS_SHEET);
		Map<String, List<Object>> lists = new LinkedHashMap<>();
		lists.put("Thể loại|" + LIST_CATEGORY, new ArrayList<>(List.of((Object[]) displayNames(BookCategory.values()))));
		lists.put("Nguồn gốc|" + LIST_ORIGIN, new ArrayList<>(List.of((Object[]) displayNames(BookOrigin.values()))));
		lists.put("Loại bìa|" + LIST_COVER, new ArrayList<>(COVERS));
		lists.put("Ngôn ngữ|" + LIST_LANGUAGE, new ArrayList<>(LANGUAGES));
		lists.put("Loại văn phòng phẩm|" + LIST_STATIONERY_TYPE,
				new ArrayList<>(List.of((Object[]) displayNames(StationeryType.values()))));
		lists.put("Thương hiệu|" + LIST_BRAND, new ArrayList<>(brands.stream().map(ImportTemplates::brandLabel).toList()));
		lists.put("VAT (%)|" + LIST_VAT, new ArrayList<>(ImportValues.VAT_RATES.stream().sorted().map(v -> (Object) v)
				.toList()));
		int c = 0;
		XSSFRow header = sheet.createRow(0);
		for (Map.Entry<String, List<Object>> entry : lists.entrySet()) {
			String[] parts = entry.getKey().split("\\|");
			XSSFCell title = header.createCell(c);
			title.setCellValue(parts[0]);
			title.setCellStyle(styles.bold);
			List<Object> values = entry.getValue();
			for (int i = 0; i < values.size(); i++) {
				XSSFRow row = sheet.getRow(i + 1) == null ? sheet.createRow(i + 1) : sheet.getRow(i + 1);
				XSSFCell cell = row.createCell(c);
				if (values.get(i) instanceof Number number) {
					cell.setCellValue(number.doubleValue());
				} else {
					cell.setCellValue(String.valueOf(values.get(i)));
				}
			}
			String letter = CellReference.convertNumToColString(c);
			int last = Math.max(2, values.size() + 1);
			Name name = workbook.createName();
			name.setNameName(parts[1]);
			name.setRefersToFormula(ImportWorkbookReader.LISTS_SHEET + "!$" + letter + "$2:$" + letter + "$" + last);
			sheet.setColumnWidth(c, 30 * 256);
			c++;
		}
		// Ô phiên bản mẫu (H1, H2): file cũ hơn mức hỗ trợ bị từ chối
		CellReference version = new CellReference(ImportWorkbookReader.VERSION_CELL);
		XSSFCell title = header.createCell(version.getCol());
		title.setCellValue("Phiên bản mẫu");
		title.setCellStyle(styles.bold);
		XSSFRow versionRow = sheet.getRow(version.getRow()) == null ? sheet.createRow(version.getRow())
				: sheet.getRow(version.getRow());
		versionRow.createCell(version.getCol()).setCellValue(ImportWorkbookReader.TEMPLATE_VERSION);
		sheet.setColumnWidth(version.getCol(), 20 * 256);
		Name name = workbook.createName();
		name.setNameName(ImportWorkbookReader.VERSION_NAME);
		String letter = CellReference.convertNumToColString(version.getCol());
		name.setRefersToFormula(ImportWorkbookReader.LISTS_SHEET + "!$" + letter + "$" + (version.getRow() + 1));
		workbook.setSheetHidden(workbook.getSheetIndex(sheet), true);
	}

	static String brandLabel(Brand brand) {
		return brand.getBrandId() + " - " + brand.getName();
	}

	private static String[] displayNames(Enum<?>[] values) {
		String[] names = new String[values.length];
		for (int i = 0; i < values.length; i++) {
			names[i] = switch (values[i]) {
			case BookCategory category -> category.displayName();
			case BookOrigin origin -> origin.displayName();
			case StationeryType type -> type.displayName();
			default -> values[i].name();
			};
		}
		return names;
	}

	private static byte[] bytes(XSSFWorkbook workbook) throws IOException {
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		workbook.write(out);
		return out.toByteArray();
	}

	/** Kiểu ô dùng chung. */
	private static final class Styles {

		final XSSFCellStyle title;
		final XSSFCellStyle bold;
		final XSSFCellStyle wrap;
		final XSSFCellStyle header;
		final XSSFCellStyle requiredHeader;
		final XSSFCellStyle errorHeader;
		final XSSFCellStyle text;
		final XSSFCellStyle error;

		Styles(XSSFWorkbook workbook) {
			XSSFFont boldFont = workbook.createFont();
			boldFont.setBold(true);
			XSSFFont titleFont = workbook.createFont();
			titleFont.setBold(true);
			titleFont.setFontHeightInPoints((short) 14);
			XSSFFont redFont = workbook.createFont();
			redFont.setColor(new org.apache.poi.xssf.usermodel.XSSFColor(new byte[] { (byte) 0xC0, 0, 0 }, null));
			XSSFFont redBoldFont = workbook.createFont();
			redBoldFont.setBold(true);
			redBoldFont.setColor(new org.apache.poi.xssf.usermodel.XSSFColor(new byte[] { (byte) 0xC0, 0, 0 }, null));

			title = workbook.createCellStyle();
			title.setFont(titleFont);
			bold = workbook.createCellStyle();
			bold.setFont(boldFont);
			wrap = workbook.createCellStyle();
			wrap.setWrapText(true);
			wrap.setVerticalAlignment(VerticalAlignment.TOP);
			header = headerStyle(workbook, boldFont, new byte[] { (byte) 0xE7, (byte) 0xE6, (byte) 0xE6 });
			requiredHeader = headerStyle(workbook, boldFont, new byte[] { (byte) 0xDD, (byte) 0xEB, (byte) 0xF7 });
			errorHeader = headerStyle(workbook, redBoldFont, new byte[] { (byte) 0xFC, (byte) 0xE4, (byte) 0xD6 });
			text = workbook.createCellStyle();
			text.setDataFormat(workbook.createDataFormat().getFormat("@"));
			error = workbook.createCellStyle();
			error.setFont(redFont);
			error.setWrapText(true);
			error.setVerticalAlignment(VerticalAlignment.TOP);
		}

		private static XSSFCellStyle headerStyle(XSSFWorkbook workbook, XSSFFont font, byte[] rgb) {
			XSSFCellStyle style = workbook.createCellStyle();
			style.setFont(font);
			style.setWrapText(true);
			style.setAlignment(HorizontalAlignment.CENTER);
			style.setVerticalAlignment(VerticalAlignment.CENTER);
			style.setFillForegroundColor(new org.apache.poi.xssf.usermodel.XSSFColor(rgb, null));
			style.setFillPattern(FillPatternType.SOLID_FOREGROUND);
			style.setBorderBottom(BorderStyle.THIN);
			style.setBorderTop(BorderStyle.THIN);
			style.setBorderLeft(BorderStyle.THIN);
			style.setBorderRight(BorderStyle.THIN);
			return style;
		}
	}
}
