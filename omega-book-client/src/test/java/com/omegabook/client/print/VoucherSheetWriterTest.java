package com.omegabook.client.print;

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

class VoucherSheetWriterTest {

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

		VoucherSheetWriter.write(batch, codes(9), out);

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
	void writesFileWithPdfExtension() throws Exception {
		Path file = VoucherSheetWriter.withExtension(dir.resolve("phieu"));
		VoucherSheetWriter.write(file, VoucherFixtures.detail(VoucherFixtures.amountBatch(), null), codes(1));

		assertEquals("phieu.pdf", file.getFileName().toString());
		assertTrue(file.toFile().length() > 1000);
	}

	@Test
	void refusesEmptyOrMaskedCodes() {
		var batch = VoucherFixtures.detail(VoucherFixtures.percentBatch(), List.of());

		assertThrows(IllegalArgumentException.class,
				() -> VoucherSheetWriter.write(batch, List.of(), new ByteArrayOutputStream()));
		assertThrows(IllegalArgumentException.class, () -> VoucherSheetWriter.write(batch,
				List.of(VoucherFixtures.code(1, "****-***R", VoucherCodeStatus.ISSUED, true)),
				new ByteArrayOutputStream()));
	}

	@Test
	void termsAlwaysSayNoCash() {
		var given = VoucherFixtures.detail(VoucherFixtures.percentBatch(), List.of("Giảm 10%", " "));
		assertEquals(List.of("Giảm 10%", VoucherSheetWriter.NO_CASH), VoucherSheetWriter.terms(given));

		var already = VoucherFixtures.detail(VoucherFixtures.percentBatch(),
				List.of("Không quy đổi thành tiền mặt."));
		assertEquals(List.of("Không quy đổi thành tiền mặt."), VoucherSheetWriter.terms(already));

		List<String> built = VoucherSheetWriter.terms(VoucherFixtures.detail(VoucherFixtures.percentBatch(), null));
		assertTrue(built.contains("Áp dụng tại: Omega Book Quận 1"));
		assertTrue(built.contains("Đối tượng: Thành viên từ hạng Vàng"));
		assertEquals(VoucherSheetWriter.NO_CASH, built.getLast());
	}

	@Test
	void countsPages() {
		assertEquals(0, VoucherSheetWriter.pages(0));
		assertEquals(1, VoucherSheetWriter.pages(8));
		assertEquals(2, VoucherSheetWriter.pages(9));
	}
}
