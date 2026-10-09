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

import com.omegabook.common.dto.voucher.VoucherCodeDto;
import com.omegabook.common.enums.VoucherCodeStatus;
import com.omegabook.common.voucher.VoucherCodes;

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
		PdfContent content = PdfContent.of(pdf).isVietnameseA4();
		assertEquals(2, content.pages);
		content.has("OMEGA BOOK - VOUCHER", "Tết 2026", "Giảm 10% (tối đa 30.000 ₫)", "TET26-K7QM-8XPB-R",
				"TET26-K7QM-8XPJ-R", "- Mức giảm: 10%, tối đa 30.000 ₫", "- Đơn tối thiểu: 200.000 ₫",
				"- Đối tượng: Thành viên từ hạng Vàng", "- Hạn dùng: Từ 15/12/2026 đến 28/02/2027",
				"- Áp dụng tại: Omega Book Quận 1", "- " + VoucherSheetPdf.NO_CASH);
		// Mỗi phiếu một mã vạch Code 128 của mã đã chuẩn hoá (bỏ gạch nối), thu ngân quét vào ô voucher
		assertEquals(codes(9).stream().map(code -> VoucherCodes.normalize(code.code())).sorted().toList(),
				content.barcodes.stream().sorted().toList());
	}

	@Test
	void manyTermsStillFitIncludingNoCashSentence() throws Exception {
		// Bảy điều kiện của server + câu "không quy đổi": bản in bằng iText 5 cắt mất các dòng cuối của ô
		var batch = VoucherFixtures.detail(VoucherFixtures.amountBatch(), List.of("Giảm 20.000đ",
				"Áp dụng cho đơn từ 100.000đ", "Không dùng cùng khuyến mãi hoá đơn", "Mọi khách hàng",
				"Hạn dùng: đến 22/01/2027", "Áp dụng tại: OmegaBook Nguyễn Văn Bảo",
				"Mỗi hoá đơn dùng một mã, mỗi mã dùng một lần"));
		ByteArrayOutputStream out = new ByteArrayOutputStream();

		VoucherSheetPdf.write(batch, List.of(VoucherFixtures.code(1, "KT-HQR9-GHYP-4", VoucherCodeStatus.NEW, false),
				VoucherFixtures.code(2, "KT-9TKR-52AJ-3", VoucherCodeStatus.ISSUED, false)), Letterhead.DEFAULT, out);

		PdfContent content = PdfContent.of(out.toByteArray()).isVietnameseA4();
		assertEquals(1, content.pages);
		content.has("Hạn dùng của mã: 15/12/2026 - 14/01/2027", "- Mỗi hoá đơn dùng một mã, mỗi mã dùng một lần");
		assertEquals(2, content.text.split(java.util.regex.Pattern.quote("- " + VoucherSheetPdf.NO_CASH), -1).length - 1,
				"câu \"không quy đổi\" trên cả hai phiếu:\n" + content.text);
		assertEquals(List.of("KT9TKR52AJ3", "KTHQR9GHYP4"), content.barcodes.stream().sorted().toList());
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
