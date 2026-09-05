package com.omegabook.client.print;

import java.io.IOException;
import java.nio.file.Path;

import com.itextpdf.text.DocumentException;
import com.omegabook.common.dto.cash.CashSessionDto;
import com.omegabook.common.dto.cash.DayCloseDto;
import com.omegabook.documents.CashPdf;

/** Phiếu kết ca, phiếu kết toán ngày PDF của máy quầy, nội dung do {@link CashPdf} dựng. */
public final class CashPdfWriter {

	private CashPdfWriter() {
	}

	public static Path write(CashSessionDto session) throws IOException, DocumentException {
		return PdfFiles.write(BillPdfWriter.defaultDirectory().resolve(session.sessionId() + ".pdf"),
				out -> CashPdf.write(session, ClientLetterhead.current(), out));
	}

	public static Path write(DayCloseDto dayClose) throws IOException, DocumentException {
		return PdfFiles.write(BillPdfWriter.defaultDirectory().resolve(dayClose.dayCloseId() + ".pdf"),
				out -> CashPdf.write(dayClose, ClientLetterhead.current(), out));
	}
}
