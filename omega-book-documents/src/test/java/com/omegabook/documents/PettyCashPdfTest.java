package com.omegabook.documents;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.omegabook.common.dto.cash.CashSessionDto;
import com.omegabook.common.dto.cash.CashTotalsDto;
import com.omegabook.common.dto.pettycash.PettyCashDto;
import com.omegabook.common.enums.PettyCashCategory;
import com.omegabook.common.enums.PettyCashKind;
import com.omegabook.common.enums.PettyCashStatus;

class PettyCashPdfTest {

	private static final LocalDateTime AT = LocalDateTime.of(2026, 12, 25, 9, 15);

	@Test
	void writesPaymentSlipWithAmountInWordsAndSignatures() throws Exception {
		PettyCashDto slip = slip(PettyCashKind.CASH_OUT, PettyCashCategory.OFFICE_SUPPLIES, "PC251220260001",
				PettyCashStatus.DONE, "Lê Hoàng Khang");
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		PettyCashPdf.write(slip, Letterhead.DEFAULT, out);

		assertEquals("%PDF", new String(out.toByteArray(), 0, 4, StandardCharsets.US_ASCII));
		PdfContent.of(out.toByteArray()).isVietnameseA4().has("OMEGA BOOK", "PHIẾU CHI", "Số: PC251220260001",
				"Ngày 25/12/2026 09:15", "Họ tên người nhận tiền:", "Nhà sách Phương Nam", "Lí do chi:",
				"Mua giấy in hoá đơn", "Khoản mục:", "Mua văn phòng phẩm", "750.000 ₫",
				"Bảy trăm năm mươi nghìn đồng", "HĐ 0012345 (chứng từ gốc)", "Omega Gò Vấp - Quầy 2 (ca CA251220260001)",
				"Duyệt chi vượt hạn mức:", "Lê Hoàng Khang", "Người lập phiếu", "Người nhận tiền", "Quản lí",
				"(Kí, ghi rõ họ tên)").lacks("PHIẾU THU", "ĐÃ HUỶ");
	}

	@Test
	void writesVoidedReceiptSlip() throws Exception {
		PettyCashDto slip = slip(PettyCashKind.CASH_IN, PettyCashCategory.ADVANCE_RETURN, "PT251220260001",
				PettyCashStatus.VOIDED, null);
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		PettyCashPdf.write(slip, Letterhead.DEFAULT, out);

		PdfContent.of(out.toByteArray()).has("PHIẾU THU", "Số: PT251220260001", "Họ tên người nộp tiền:", "Lí do thu:",
				"Thu hoàn tạm ứng", "Hai trăm nghìn đồng", "Người nộp tiền",
				"ĐÃ HUỶ lúc 25/12/2026 10:15 bởi Lê Hoàng Khang: Lập nhầm").lacks("PHIẾU CHI", "Duyệt chi vượt hạn mức");
	}

	@Test
	void sessionSlipShowsPettyCashLines() throws Exception {
		CashSessionDto base = CashPdfTest.session();
		CashTotalsDto totals = new CashTotalsDto(12, 2_400_000, 900_000, 50_000, 0, 1_000_000, 0, 0, 120_000, 30_000);
		CashSessionDto session = new CashSessionDto(base.sessionId(), base.storeId(), base.storeName(),
				base.registerId(), base.registerName(), base.status(), base.businessDate(), base.blind(),
				base.openedAt(), base.openedById(), base.openedByName(), base.openingCounted(), base.openingExpected(),
				base.openingNote(), base.closedAt(), base.closedById(), base.closedByName(), base.witnessId(),
				base.witnessName(), base.closedOnBehalf(), base.expected(), base.counted(), base.variance(),
				base.keptFloat(), base.handedOver(), base.closingNote(), base.explanation(), base.needsReview(),
				base.reviewedByName(), base.reviewedAt(), base.reviewNote(), totals, base.openingCounts(),
				base.closingCounts(), base.drops());
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		CashPdf.write(session, Letterhead.DEFAULT, out);
		PdfContent.of(out.toByteArray()).has("Phiếu chi (ngoài bán hàng)", "-120.000 ₫", "Phiếu thu (ngoài bán hàng)",
				"30.000 ₫");
		// Ca không có phiếu thu chi: không in dòng trống.
		ByteArrayOutputStream plain = new ByteArrayOutputStream();
		CashPdf.write(base, Letterhead.DEFAULT, plain);
		PdfContent.of(plain.toByteArray()).lacks("Phiếu chi (ngoài bán hàng)", "Phiếu thu (ngoài bán hàng)");
	}

	private static PettyCashDto slip(PettyCashKind kind, PettyCashCategory category, String id, PettyCashStatus status,
			String approver) {
		boolean out = kind == PettyCashKind.CASH_OUT;
		boolean voided = status == PettyCashStatus.VOIDED;
		return new PettyCashDto(id, kind, category, category.displayName(), out ? 750_000 : 200_000,
				out ? "Mua giấy in hoá đơn" : "Hoàn tạm ứng tiền ship", out ? "Nhà sách Phương Nam" : "Trần Thị Bán",
				out ? "HĐ 0012345" : null, status, "ST001", "Omega Gò Vấp", "ST001-Q2", "Quầy 2", "CA251220260001",
				true, LocalDate.of(2026, 12, 25), AT, "NV1", "Trần Thị Bán", approver == null ? null : "NV2", approver,
				approver == null ? null : AT, voided ? AT.plusHours(1) : null, voided ? "NV2" : null,
				voided ? "Lê Hoàng Khang" : null, voided ? "Lập nhầm" : null, List.of());
	}
}
