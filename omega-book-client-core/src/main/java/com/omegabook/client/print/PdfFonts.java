package com.omegabook.client.print;

import java.io.IOException;
import java.io.InputStream;

import com.itextpdf.text.DocumentException;
import com.itextpdf.text.pdf.BaseFont;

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
