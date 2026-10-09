package com.omegabook.documents;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import org.openpdf.text.pdf.PRStream;
import org.openpdf.text.pdf.PdfArray;
import org.openpdf.text.pdf.PdfDictionary;
import org.openpdf.text.pdf.PdfName;
import org.openpdf.text.pdf.PdfNumber;
import org.openpdf.text.pdf.PdfObject;
import org.openpdf.text.pdf.PdfReader;
import org.openpdf.text.pdf.PdfString;
import org.openpdf.text.pdf.parser.PdfTextExtractor;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.BinaryBitmap;
import com.google.zxing.DecodeHintType;
import com.google.zxing.FormatException;
import com.google.zxing.NotFoundException;
import com.google.zxing.RGBLuminanceSource;
import com.google.zxing.common.HybridBinarizer;
import com.google.zxing.oned.Code128Reader;

/**
 * Đọc lại PDF đã dựng (OpenPDF) để kiểm tra nội dung mà không vẽ trang ra ảnh: chữ của từng trang, khổ giấy, ngôn
 * ngữ tài liệu, font nhúng, và nội dung mã vạch Code 128 (giải mã ảnh mã vạch nhúng trong PDF bằng ZXing).
 */
final class PdfContent {

	/** Chữ của mọi trang (khoảng trắng đã gộp, xem {@link #normalize(String)}), các trang cách nhau một dòng. */
	final String text;
	final int pages;
	final float pageWidth;
	final float pageHeight;
	final String language;
	/** Mỗi font của tài liệu: tên (bỏ tiền tố tập con), bảng mã, có nhúng và có ToUnicode không. */
	final List<String> fonts;
	/** Nội dung các ảnh mã vạch (mỗi ảnh một lần, ảnh dùng lại nhiều chỗ chỉ tính một). */
	final List<String> barcodes;

	private PdfContent(byte[] pdf) throws IOException {
		assertEquals("%PDF-", new String(pdf, 0, 5, StandardCharsets.US_ASCII));
		PdfReader reader = new PdfReader(pdf);
		try {
			PdfTextExtractor extractor = new PdfTextExtractor(reader);
			List<String> texts = new ArrayList<>();
			List<String> fontNames = new ArrayList<>();
			List<String> codes = new ArrayList<>();
			List<PdfObject> seenImages = new ArrayList<>();
			for (int page = 1; page <= reader.getNumberOfPages(); page++) {
				texts.add(normalize(extractor.getTextFromPage(page)));
				PdfDictionary resources = reader.getPageN(page).getAsDict(PdfName.RESOURCES);
				collectFonts(resources, fontNames);
				collectBarcodes(resources, seenImages, codes);
			}
			text = String.join("\n", texts);
			pages = reader.getNumberOfPages();
			pageWidth = reader.getPageSize(1).getWidth();
			pageHeight = reader.getPageSize(1).getHeight();
			PdfString lang = reader.getCatalog().getAsString(PdfName.LANG);
			language = lang == null ? null : lang.toUnicodeString();
			fonts = List.copyOf(fontNames);
			barcodes = List.copyOf(codes);
		} finally {
			reader.close();
		}
	}

	static PdfContent of(byte[] pdf) throws IOException {
		return new PdfContent(pdf);
	}

	/**
	 * Gộp khoảng trắng để so chữ: khoảng trắng không ngắt (trong số tiền "190.000 ₫") và nhiều dấu cách liền nhau
	 * thành một dấu cách, bỏ dấu cách đầu / cuối dòng. Bộ đọc chữ của OpenPDF thêm dấu cách theo khoảng hở giữa các
	 * chữ nên số dấu cách không cố định.
	 */
	static String normalize(String text) {
		return text.replaceAll("[ \\t\\u00a0\\u202f]+", " ").replaceAll("(?m)^ | $", "");
	}

	/** Có đủ các đoạn chữ (cũng gộp khoảng trắng của đoạn cần tìm). */
	PdfContent has(String... parts) {
		for (String part : parts) {
			String expected = normalize(part);
			assertTrue(text.contains(expected), () -> "Thiếu \"" + expected + "\" trong:\n" + text);
		}
		return this;
	}

	PdfContent lacks(String... parts) {
		for (String part : parts) {
			String unexpected = normalize(part);
			assertFalse(text.contains(unexpected), () -> "Không được có \"" + unexpected + "\" trong:\n" + text);
		}
		return this;
	}

	/**
	 * Khổ A4 đứng, ngôn ngữ {@code VN}, chỉ một font: Arial Unicode MS nhúng (tập con), bảng mã Identity-H, có
	 * ToUnicode (chép / tìm được chữ có dấu).
	 */
	PdfContent isVietnameseA4() {
		assertEquals(595, pageWidth, 0.5f, "rộng trang (A4)");
		assertEquals(842, pageHeight, 0.5f, "cao trang (A4)");
		assertEquals("VN", language);
		assertEquals(List.of("ArialUnicodeMS Identity-H embedded toUnicode"), fonts);
		return this;
	}

	// ---------------------------------------------------------------- font

	private static void collectFonts(PdfDictionary resources, List<String> names) {
		PdfDictionary fonts = resources == null ? null : resources.getAsDict(PdfName.FONT);
		if (fonts == null) {
			return;
		}
		for (PdfName key : fonts.getKeys()) {
			PdfDictionary font = (PdfDictionary) PdfReader.getPdfObject(fonts.get(key));
			PdfArray descendants = font.getAsArray(PdfName.DESCENDANTFONTS);
			PdfDictionary descendant = descendants == null ? null
					: (PdfDictionary) PdfReader.getPdfObject(descendants.getPdfObject(0));
			PdfDictionary descriptor = descendant == null ? null : descendant.getAsDict(PdfName.FONTDESCRIPTOR);
			boolean embedded = descriptor != null && descriptor.get(PdfName.FONTFILE2) != null;
			String base = PdfName.decodeName(String.valueOf(font.getAsName(PdfName.BASEFONT)));
			String entry = base.replaceFirst("^[A-Z]{6}\\+", "") + " "
					+ PdfName.decodeName(String.valueOf(font.getAsName(PdfName.ENCODING)))
					+ (embedded ? " embedded" : "") + (font.get(PdfName.TOUNICODE) != null ? " toUnicode" : "");
			if (!names.contains(entry)) {
				names.add(entry);
			}
		}
	}

	// ---------------------------------------------------------------- mã vạch

	private static void collectBarcodes(PdfDictionary resources, List<PdfObject> seen, List<String> codes)
			throws IOException {
		PdfDictionary xobjects = resources == null ? null : resources.getAsDict(PdfName.XOBJECT);
		if (xobjects == null) {
			return;
		}
		for (PdfName key : xobjects.getKeys()) {
			PdfObject reference = xobjects.get(key);
			if (PdfReader.getPdfObject(reference) instanceof PRStream image
					&& PdfName.IMAGE.equals(image.getAsName(PdfName.SUBTYPE))
					&& seen.stream().noneMatch(other -> String.valueOf(other).equals(String.valueOf(reference)))) {
				seen.add(reference);
				codes.add(decodeCode128(image));
			}
		}
	}

	/** Giải mã ảnh (RGB, xám hoặc bảng màu RGB, 8 bit) thành chuỗi Code 128; ảnh không có mã vạch thì trả "?". */
	private static String decodeCode128(PRStream image) throws IOException {
		int width = ((PdfNumber) PdfReader.getPdfObject(image.get(PdfName.WIDTH))).intValue();
		int height = ((PdfNumber) PdfReader.getPdfObject(image.get(PdfName.HEIGHT))).intValue();
		assertEquals(8, ((PdfNumber) PdfReader.getPdfObject(image.get(PdfName.BITSPERCOMPONENT))).intValue());
		byte[] samples = PdfReader.getStreamBytes(image);
		PdfObject colorSpace = PdfReader.getPdfObject(image.get(PdfName.COLORSPACE));
		int[] rgb = new int[width * height];
		if (PdfName.DEVICERGB.equals(colorSpace)) {
			for (int i = 0; i < rgb.length; i++) {
				rgb[i] = (samples[3 * i] & 0xff) << 16 | (samples[3 * i + 1] & 0xff) << 8 | samples[3 * i + 2] & 0xff;
			}
		} else if (PdfName.DEVICEGRAY.equals(colorSpace)) {
			for (int i = 0; i < rgb.length; i++) {
				int g = samples[i] & 0xff;
				rgb[i] = g << 16 | g << 8 | g;
			}
		} else {
			PdfArray indexed = (PdfArray) colorSpace;
			assertEquals(PdfName.INDEXED, indexed.getAsName(0));
			assertEquals(PdfName.DEVICERGB, PdfReader.getPdfObject(indexed.getPdfObject(1)));
			PdfObject lookupObject = PdfReader.getPdfObject(indexed.getPdfObject(3));
			byte[] lookup = lookupObject instanceof PRStream stream ? PdfReader.getStreamBytes(stream)
					: ((PdfString) lookupObject).getOriginalBytes();
			for (int i = 0; i < rgb.length; i++) {
				int index = 3 * (samples[i] & 0xff);
				rgb[i] = (lookup[index] & 0xff) << 16 | (lookup[index + 1] & 0xff) << 8 | lookup[index + 2] & 0xff;
			}
		}
		// Viền trắng (vùng yên tĩnh) quanh ảnh để bộ đọc thấy rõ vạch đầu / cuối
		int pad = 20;
		int paddedWidth = width + 2 * pad;
		int paddedHeight = height + 2 * pad;
		int[] padded = new int[paddedWidth * paddedHeight];
		Arrays.fill(padded, 0xffffff);
		for (int y = 0; y < height; y++) {
			System.arraycopy(rgb, y * width, padded, (y + pad) * paddedWidth + pad, width);
		}
		Map<DecodeHintType, Object> hints = new EnumMap<>(DecodeHintType.class);
		hints.put(DecodeHintType.POSSIBLE_FORMATS, List.of(BarcodeFormat.CODE_128));
		hints.put(DecodeHintType.TRY_HARDER, Boolean.TRUE);
		try {
			return new Code128Reader().decode(new BinaryBitmap(new HybridBinarizer(
					new RGBLuminanceSource(paddedWidth, paddedHeight, padded))), hints).getText();
		} catch (NotFoundException | FormatException e) {
			return "?";
		}
	}
}
