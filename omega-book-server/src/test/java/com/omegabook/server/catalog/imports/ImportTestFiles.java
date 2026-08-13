package com.omegabook.server.catalog.imports;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.zip.CRC32;

import javax.imageio.ImageIO;

import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.util.Units;
import org.apache.poi.xssf.usermodel.XSSFCell;
import org.apache.poi.xssf.usermodel.XSSFClientAnchor;
import org.apache.poi.xssf.usermodel.XSSFDrawing;
import org.apache.poi.xssf.usermodel.XSSFPicture;
import org.apache.poi.xssf.usermodel.XSSFRow;
import org.apache.poi.xssf.usermodel.XSSFSheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

import com.omegabook.common.enums.ProductImportColumn;
import com.omegabook.common.enums.ProductKind;
import com.omegabook.server.domain.Brand;

/**
 * Dựng file Excel nhập sản phẩm trong bộ nhớ cho test: mở file mẫu thật, điền dòng, dán ảnh nổi theo toạ độ.
 * Chỉ số dòng ở đây là chỉ số POI (bắt đầu từ 0; dòng 0 là tiêu đề, dòng 1 là dòng 2 trong Excel).
 */
final class ImportTestFiles {

	static final List<Brand> BRANDS = List.of(new Brand("TH0001", "Thiên Long", "Việt Nam"),
			new Brand("TH0002", "Deli", "Trung Quốc"));

	/** Dòng dữ liệu cao 80pt (theo file mẫu). */
	static final long ROW_EMU = Math.round(ImportTemplates.DATA_ROW_HEIGHT * Units.EMU_PER_POINT);

	private ImportTestFiles() {
	}

	// ------------------------------------------------------------------------------------------------ mã

	/** Thêm số kiểm tra GTIN (mod 10, trọng số 3/1 từ phải sang) vào thân mã. */
	static String withCheckDigit(String body) {
		int sum = 0;
		for (int i = 0; i < body.length(); i++) {
			int digit = body.charAt(body.length() - 1 - i) - '0';
			sum += digit * (i % 2 == 0 ? 3 : 1);
		}
		return body + (10 - sum % 10) % 10;
	}

	/** ISBN-13 hợp lệ thứ {@code n} (978604 + 6 chữ số + số kiểm tra). */
	static String isbn(int n) {
		return withCheckDigit("978604" + String.format("%06d", n));
	}

	/** Mã vạch EAN-13 hợp lệ (đầu 893) thứ {@code n}. */
	static String barcode(int n) {
		return withCheckDigit("893" + String.format("%09d", n));
	}

	// ------------------------------------------------------------------------------------------------ ảnh

	static byte[] png(int width, int height, Color color) {
		return encode(image(width, height, color, BufferedImage.TYPE_INT_ARGB), "png");
	}

	static byte[] jpeg(int width, int height, Color color) {
		return encode(image(width, height, color, BufferedImage.TYPE_INT_RGB), "jpeg");
	}

	static byte[] gif(int width, int height, Color color) {
		return encode(image(width, height, color, BufferedImage.TYPE_INT_RGB), "gif");
	}

	static byte[] bmp(int width, int height) {
		return encode(image(width, height, Color.GRAY, BufferedImage.TYPE_INT_RGB), "bmp");
	}

	private static BufferedImage image(int width, int height, Color color, int type) {
		BufferedImage image = new BufferedImage(width, height, type);
		Graphics2D g = image.createGraphics();
		try {
			g.setColor(color);
			g.fillRect(0, 0, width, height);
			g.setColor(Color.BLACK);
			g.drawLine(0, 0, width - 1, height - 1);
		} finally {
			g.dispose();
		}
		return image;
	}

	private static byte[] encode(BufferedImage image, String format) {
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		try {
			if (!ImageIO.write(image, format, out)) {
				throw new IllegalStateException("ImageIO không ghi được " + format);
			}
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
		return out.toByteArray();
	}

	/** PNG chỉ có phần đầu (IHDR) khai kích thước tuỳ ý: đọc được kích thước nhưng không giải mã được. */
	static byte[] pngHeaderOnly(int width, int height) {
		ByteBuffer ihdr = ByteBuffer.allocate(13).putInt(width).putInt(height).put((byte) 8).put((byte) 2)
				.put((byte) 0).put((byte) 0).put((byte) 0);
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		out.writeBytes(new byte[] { (byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A });
		chunk(out, "IHDR", ihdr.array());
		chunk(out, "IEND", new byte[0]);
		return out.toByteArray();
	}

	private static void chunk(ByteArrayOutputStream out, String type, byte[] data) {
		byte[] typeBytes = type.getBytes(StandardCharsets.US_ASCII);
		out.writeBytes(ByteBuffer.allocate(4).putInt(data.length).array());
		out.writeBytes(typeBytes);
		out.writeBytes(data);
		CRC32 crc = new CRC32();
		crc.update(typeBytes);
		crc.update(data);
		out.writeBytes(ByteBuffer.allocate(4).putInt((int) crc.getValue()).array());
	}

	// ------------------------------------------------------------------------------------------------ dòng mẫu

	/** Một dòng sách hợp lệ (giá trị như người dùng gõ; số là ô kiểu số). */
	static Map<ProductImportColumn, Object> book(String isbn, String name) {
		Map<ProductImportColumn, Object> values = new EnumMap<>(ProductImportColumn.class);
		if (isbn != null) {
			values.put(ProductImportColumn.BOOK_ISBN, isbn);
		}
		values.put(ProductImportColumn.BOOK_NAME, name);
		values.put(ProductImportColumn.BOOK_AUTHOR, "Nguyễn Nhật Ánh");
		values.put(ProductImportColumn.BOOK_PUBLISHER, "NXB Trẻ");
		values.put(ProductImportColumn.BOOK_PUBLISH_YEAR, 2020);
		values.put(ProductImportColumn.BOOK_PAGES, 220);
		values.put(ProductImportColumn.BOOK_COVER, "Bìa mềm");
		values.put(ProductImportColumn.BOOK_LANGUAGE, "Tiếng Việt");
		values.put(ProductImportColumn.BOOK_ORIGIN, "Trong nước");
		values.put(ProductImportColumn.BOOK_CATEGORY, "Văn học");
		values.put(ProductImportColumn.BOOK_PRICE, 120000);
		values.put(ProductImportColumn.BOOK_VAT, 5);
		return values;
	}

	/** Một dòng văn phòng phẩm hợp lệ. */
	static Map<ProductImportColumn, Object> stationery(String barcode, String name) {
		Map<ProductImportColumn, Object> values = new EnumMap<>(ProductImportColumn.class);
		if (barcode != null) {
			values.put(ProductImportColumn.STATIONERY_BARCODE, barcode);
		}
		values.put(ProductImportColumn.STATIONERY_NAME, name);
		values.put(ProductImportColumn.STATIONERY_TYPE, "Bút - viết");
		values.put(ProductImportColumn.STATIONERY_BRAND, "TH0001 - Thiên Long");
		values.put(ProductImportColumn.STATIONERY_COLOR, "Xanh");
		values.put(ProductImportColumn.STATIONERY_MATERIAL, "Nhựa");
		values.put(ProductImportColumn.STATIONERY_ORIGIN, "Việt Nam");
		values.put(ProductImportColumn.STATIONERY_WEIGHT, 10);
		values.put(ProductImportColumn.STATIONERY_PRICE, "5.000đ");
		values.put(ProductImportColumn.STATIONERY_VAT, "8%");
		return values;
	}

	// ------------------------------------------------------------------------------------------------ file

	/** File mẫu thật (có sheet Sach, VanPhongPham, phiên bản mẫu) để điền dữ liệu. */
	static Builder fromTemplate() {
		return new Builder(ImportTemplates.template(BRANDS));
	}

	static final class Builder {

		final XSSFWorkbook workbook;

		Builder(byte[] file) {
			try {
				workbook = new XSSFWorkbook(new ByteArrayInputStream(file));
			} catch (IOException e) {
				throw new UncheckedIOException(e);
			}
		}

		XSSFSheet sheet(ProductKind kind) {
			return workbook.getSheet(ImportWorkbookReader.sheetName(kind));
		}

		static int column(ProductImportColumn column) {
			return ProductImportColumn.of(column.kind()).indexOf(column);
		}

		/** Ghi một ô (chuỗi hoặc số); {@code null} xoá ô. */
		Builder cell(int rowIndex, ProductImportColumn column, Object value) {
			XSSFSheet sheet = sheet(column.kind());
			XSSFRow row = sheet.getRow(rowIndex) == null ? sheet.createRow(rowIndex) : sheet.getRow(rowIndex);
			int c = column(column);
			if (value == null) {
				if (row.getCell(c) != null) {
					row.removeCell(row.getCell(c));
				}
				return this;
			}
			XSSFCell cell = row.getCell(c) == null ? row.createCell(c) : row.getCell(c);
			if (value instanceof Number number) {
				cell.setCellValue(number.doubleValue());
			} else {
				cell.setCellValue(String.valueOf(value));
			}
			return this;
		}

		Builder row(int rowIndex, Map<ProductImportColumn, Object> values) {
			values.forEach((column, value) -> cell(rowIndex, column, value));
			return this;
		}

		/**
		 * Dán ảnh nổi: từ dòng {@code row1} lệch {@code dy1Points} tới dòng {@code row2} lệch {@code dy2Points}, trong
		 * cột {@code column} từ {@code dx1Pixels} tới {@code dx2Pixels} (tính từ mép trái cột).
		 */
		XSSFPicture picture(ProductKind kind, byte[] data, int column, int dx1Pixels, int dx2Pixels, int row1,
				double dy1Points, int row2, double dy2Points) {
			XSSFSheet sheet = sheet(kind);
			XSSFDrawing drawing = sheet.createDrawingPatriarch();
			int index = workbook.addPicture(data, pictureType(data));
			XSSFClientAnchor anchor = new XSSFClientAnchor(dx1Pixels * Units.EMU_PER_PIXEL,
					(int) Math.round(dy1Points * Units.EMU_PER_POINT), dx2Pixels * Units.EMU_PER_PIXEL,
					(int) Math.round(dy2Points * Units.EMU_PER_POINT), column, row1, column, row2);
			return drawing.createPicture(anchor, index);
		}

		/** Ảnh nằm gọn trong ô Ảnh của dòng {@code rowIndex}, từ {@code dx1Pixels} tới {@code dx2Pixels}. */
		XSSFPicture pictureInCell(ProductKind kind, int rowIndex, byte[] data, int dx1Pixels, int dx2Pixels) {
			int column = column(ImportWorkbookReader.imageColumn(kind));
			return picture(kind, data, column, dx1Pixels, dx2Pixels, rowIndex, 10, rowIndex, 70);
		}

		static int pictureType(byte[] data) {
			if ((data[0] & 0xFF) == 0xFF) {
				return Workbook.PICTURE_TYPE_JPEG;
			}
			if (data[0] == 'G') {
				return XSSFWorkbook.PICTURE_TYPE_GIF;
			}
			if (data[0] == 'B') {
				return Workbook.PICTURE_TYPE_DIB;
			}
			return Workbook.PICTURE_TYPE_PNG;
		}

		byte[] bytes() {
			ByteArrayOutputStream out = new ByteArrayOutputStream();
			try {
				workbook.write(out);
				workbook.close();
			} catch (IOException e) {
				throw new UncheckedIOException(e);
			}
			return out.toByteArray();
		}

		Path write(Path directory) {
			try {
				Path file = Files.createTempFile(directory, "nhap-", ".xlsx");
				Files.write(file, bytes());
				return file;
			} catch (IOException e) {
				throw new UncheckedIOException(e);
			}
		}
	}

	static Path write(Path directory, byte[] data) {
		try {
			Path file = Files.createTempFile(directory, "nhap-", ".xlsx");
			Files.write(file, data);
			return file;
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}
}
