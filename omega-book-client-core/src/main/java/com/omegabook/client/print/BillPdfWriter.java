package com.omegabook.client.print;

import java.awt.Desktop;
import java.io.IOException;
import java.nio.file.Path;

import com.itextpdf.text.DocumentException;
import com.omegabook.common.dto.sales.BillDto;
import com.omegabook.documents.BillPdf;

/**
 * Hoá đơn PDF của máy quầy (JavaFX, Swing): mỗi hoá đơn một file trong thư mục tạm của hệ điều hành. Nội dung do
 * {@link BillPdf} (omega-book-documents) dựng, cùng bố cục với PDF máy chủ trả cho web.
 */
public final class BillPdfWriter {

	private BillPdfWriter() {
	}

	public static Path defaultDirectory() {
		return Path.of(System.getProperty("java.io.tmpdir"), "omega-book", "orders");
	}

	/** Ghi hóa đơn ra file PDF và trả về đường dẫn file. */
	public static Path write(BillDto bill) throws IOException, DocumentException {
		return PdfFiles.write(defaultDirectory().resolve(BillPdf.fileName(bill)),
				out -> BillPdf.write(bill, ClientLetterhead.current(), out));
	}

	/** Mở file bằng trình xem PDF mặc định; trả về {@code false} nếu máy không hỗ trợ. */
	public static boolean open(Path file) throws IOException {
		if (!Desktop.isDesktopSupported() || !Desktop.getDesktop().isSupported(Desktop.Action.OPEN)) {
			return false;
		}
		Desktop.getDesktop().open(file.toFile());
		return true;
	}
}
