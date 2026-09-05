package com.omegabook.documents;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.itextpdf.text.pdf.PdfReader;
import com.omegabook.common.dto.voucher.VoucherCodeDto;
import com.omegabook.common.enums.VoucherCodeStatus;

class VoucherSheetPdfTest {

	@TempDir
	Path dir;

	private static List<VoucherCodeDto> codes(int count) {
		List<VoucherCodeDto> codes = new ArrayList<>();
		for (int i = 1; i <= count; i++) {
			codes.add(VoucherFixtures.code(i, "TET26-K7QM-8XP" + (char) ('A' + i % 20) + "-R", VoucherCodeStatus.NEW,
					false));
		}
		return codes;
	}

	@Test
	void writesEightVouchersPerPage() throws Exception {
		var batch = VoucherFixtures.detail(VoucherFixtures.percentBatch(), List.of());
		ByteArrayOutputStream out = new ByteArrayOutputStream();

		VoucherSheetPdf.write(batch, codes(9), Letterhead.DEFAULT, out);

		byte[] pdf = out.toByteArray();
		assertEquals("%PDF", new String(pdf, 0, 4, StandardCharsets.US_ASCII));
		PdfReader reader = new PdfReader(pdf);
		try {
			assertEquals(2, reader.getNumberOfPages());
		} finally {
			reader.close();
		}
	}

	@Test
	void refusesEmptyOrMaskedCodes() {
		var batch = VoucherFixtures.detail(VoucherFixtures.percentBatch(), List.of());

		assertThrows(IllegalArgumentException.class,
				() -> VoucherSheetPdf.write(batch, List.of(), Letterhead.DEFAULT, new ByteArrayOutputStream()));
		assertThrows(IllegalArgumentException.class, () -> VoucherSheetPdf.write(batch,
				List.of(VoucherFixtures.code(1, "****-***R", VoucherCodeStatus.ISSUED, true)), Letterhead.DEFAULT,
				new ByteArrayOutputStream()));
	}

	@Test
	void termsAlwaysSayNoCash() {
		var given = VoucherFixtures.detail(VoucherFixtures.percentBatch(), List.of("Giảm 10%", " "));
		assertEquals(List.of("Giảm 10%", VoucherSheetPdf.NO_CASH), VoucherSheetPdf.terms(given));

		var already = VoucherFixtures.detail(VoucherFixtures.percentBatch(),
				List.of("Không quy đổi thành tiền mặt."));
		assertEquals(List.of("Không quy đổi thành tiền mặt."), VoucherSheetPdf.terms(already));

		List<String> built = VoucherSheetPdf.terms(VoucherFixtures.detail(VoucherFixtures.percentBatch(), null));
		assertTrue(built.contains("Áp dụng tại: Omega Book Quận 1"));
		assertTrue(built.contains("Đối tượng: Thành viên từ hạng Vàng"));
		assertEquals(VoucherSheetPdf.NO_CASH, built.getLast());
	}

	@Test
	void countsPages() {
		assertEquals(0, VoucherSheetPdf.pages(0));
		assertEquals(1, VoucherSheetPdf.pages(8));
		assertEquals(2, VoucherSheetPdf.pages(9));
	}
}
