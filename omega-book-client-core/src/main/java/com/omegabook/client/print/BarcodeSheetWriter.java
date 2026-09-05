package com.omegabook.client.print;

import java.io.IOException;
import java.nio.file.Path;

import com.itextpdf.text.DocumentException;
import com.omegabook.documents.BarcodeSheetPdf;

/** Trang tem mã vạch ghi ra file của máy quầy, nội dung do {@link BarcodeSheetPdf} dựng. */
public final class BarcodeSheetWriter {

	public static final int LABELS = BarcodeSheetPdf.LABELS;

	private BarcodeSheetWriter() {
	}

	/** Thêm đuôi {@code .pdf} nếu tên file chưa có (bản cũ luôn thêm, kể cả khi người dùng đã gõ). */
	public static Path withExtension(Path file) {
		return PdfFiles.withExtension(file);
	}

	public static void write(Path file, String productId, String productName) throws IOException, DocumentException {
		PdfFiles.write(file, out -> BarcodeSheetPdf.write(productId, productName, out));
	}
}
