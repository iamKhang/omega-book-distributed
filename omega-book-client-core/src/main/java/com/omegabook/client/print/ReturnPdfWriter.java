package com.omegabook.client.print;

import java.io.IOException;
import java.nio.file.Path;

import org.openpdf.text.DocumentException;

import com.omegabook.common.dto.returns.ReturnOrderDto;
import com.omegabook.documents.ReturnPdf;

/** Phiếu đổi trả PDF của máy quầy, nội dung do {@link ReturnPdf} dựng. */
public final class ReturnPdfWriter {

	private ReturnPdfWriter() {
	}

	public static Path write(ReturnOrderDto order) throws IOException, DocumentException {
		return PdfFiles.write(BillPdfWriter.defaultDirectory().resolve(ReturnPdf.fileName(order)),
				out -> ReturnPdf.write(order, ClientLetterhead.current(), out));
	}
}
