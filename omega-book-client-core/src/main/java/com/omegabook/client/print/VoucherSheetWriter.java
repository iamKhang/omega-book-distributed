package com.omegabook.client.print;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Path;
import java.util.List;

import org.openpdf.text.DocumentException;

import com.omegabook.common.dto.voucher.VoucherBatchDetailDto;
import com.omegabook.common.dto.voucher.VoucherCodeDto;
import com.omegabook.documents.VoucherSheetPdf;

/** Phiếu voucher ghi ra file của máy quầy, nội dung do {@link VoucherSheetPdf} dựng. */
public final class VoucherSheetWriter {

	public static final int COLUMNS = VoucherSheetPdf.COLUMNS;
	public static final int ROWS = VoucherSheetPdf.ROWS;
	public static final int PER_PAGE = VoucherSheetPdf.PER_PAGE;
	public static final String NO_CASH = VoucherSheetPdf.NO_CASH;

	private VoucherSheetWriter() {
	}

	/** Thêm đuôi {@code .pdf} nếu tên file chưa có. */
	public static Path withExtension(Path file) {
		return PdfFiles.withExtension(file);
	}

	public static void write(Path file, VoucherBatchDetailDto batch, List<VoucherCodeDto> codes)
			throws IOException, DocumentException {
		PdfFiles.write(file, out -> write(batch, codes, out));
	}

	/**
	 * @param codes các mã cần in (mã đầy đủ, chưa che), theo thứ tự in
	 * @throws IllegalArgumentException không có mã nào hoặc có mã đã bị che
	 */
	public static void write(VoucherBatchDetailDto batch, List<VoucherCodeDto> codes, OutputStream out)
			throws IOException, DocumentException {
		VoucherSheetPdf.write(batch, codes, ClientLetterhead.current(), out);
	}

	/** Số trang cần in {@code count} phiếu. */
	public static int pages(int count) {
		return VoucherSheetPdf.pages(count);
	}
}
