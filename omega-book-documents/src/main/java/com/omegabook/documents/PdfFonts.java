package com.omegabook.documents;

import java.io.IOException;
import java.io.InputStream;

import org.openpdf.text.DocumentException;
import org.openpdf.text.Element;
import org.openpdf.text.Font;
import org.openpdf.text.pdf.BaseFont;
import org.openpdf.text.pdf.PdfName;
import org.openpdf.text.pdf.PdfString;
import org.openpdf.text.pdf.PdfWriter;
import org.openpdf.text.pdf.draw.LineSeparator;

/**
 * Font Unicode có dấu tiếng Việt cho các file PDF. Font nằm trong jar (classpath), nên client chạy được ở bất kỳ thư
 * mục nào (trước đây đọc {@code resources/fonts/...} theo thư mục làm việc).
 */
public final class PdfFonts {

	/** Tên file font trong classpath, cạnh lớp này. */
	public static final String RESOURCE = "arial-unicode-ms.ttf";

	private static volatile byte[] bytes;

	private PdfFonts() {
	}

	/** Font Unicode nhúng vào PDF (bảng mã {@code Identity-H}). */
	public static BaseFont unicode() throws DocumentException, IOException {
		return BaseFont.createFont(RESOURCE, BaseFont.IDENTITY_H, BaseFont.EMBEDDED, true, bytes(), null);
	}

	/**
	 * Ghi ngôn ngữ của tài liệu ({@code /Lang (VN)} trong catalog) như {@code PdfWriter.setLanguage("VN")} của iText 5.
	 * {@code Document.setDocumentLanguage} của OpenPDF chỉ dùng khi dàn chữ, không ghi vào file.
	 */
	static void vietnamese(PdfWriter writer) {
		writer.getExtraCatalog().put(PdfName.LANG, new PdfString("VN"));
	}

	/**
	 * Đường kẻ ngang hết khổ theo cỡ chữ {@code font}: dày 1/15 cỡ chữ, thấp hơn dòng chữ 1/3 cỡ chữ, cùng màu chữ
	 * (đúng như {@code new LineSeparator(font)} của iText 5 mà các phiếu dùng trước đây; OpenPDF không có hàm dựng
	 * đó).
	 */
	static LineSeparator separator(Font font) {
		float size = font.getSize();
		return new LineSeparator(size / 15f, 100, font.getColor(), Element.ALIGN_CENTER, -size / 3f);
	}

	private static byte[] bytes() throws IOException {
		byte[] current = bytes;
		if (current == null) {
			synchronized (PdfFonts.class) {
				current = bytes;
				if (current == null) {
					try (InputStream in = PdfFonts.class.getResourceAsStream(RESOURCE)) {
						if (in == null) {
							throw new IOException("Không tìm thấy font " + RESOURCE + " trong classpath");
						}
						current = in.readAllBytes();
					}
					bytes = current;
				}
			}
		}
		return current;
	}
}
