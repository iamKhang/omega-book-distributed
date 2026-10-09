package com.omegabook.documents;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.omegabook.common.dto.catalog.CustomerDto;
import com.omegabook.common.dto.sales.BillDto;
import com.omegabook.common.dto.sales.BillLineDto;
import com.omegabook.common.enums.CustomerRank;
import com.omegabook.common.enums.Gender;
import com.omegabook.common.enums.PaymentMethod;

class BillPdfTest {

	@Test
	void writesPdfForCashBillWithDiscountedLine() throws Exception {
		CustomerDto customer = new CustomerDto("KH1", "Trương Văn Tâm", "0565970622", 27000, CustomerRank.GOLD, false,
				Gender.MALE, LocalDate.of(1990, 1, 1), "TP HCM");
		BillDto bill = new BillDto("HD141220260001", LocalDateTime.of(2026, 12, 14, 15, 4), "NV1", "Lê Hoàng Khang",
				"OmegaBook", null, customer,
				List.of(new BillLineDto("SP1", "Sách", 2, 100_000, 10, 30_000, 170_000, "Giảm 15% sách", false),
						new BillLineDto("SP2", "Bút", 1, 20_000, 8, 0, 20_000, null, true)),
				190_000, null, 0, 190_000, PaymentMethod.CASH, 200_000, 10_000, 1_900, null, 0);

		ByteArrayOutputStream out = new ByteArrayOutputStream();
		BillPdf.write(bill, Letterhead.DEFAULT, out);

		byte[] pdf = out.toByteArray();
		assertEquals("%PDF", new String(pdf, 0, 4, StandardCharsets.US_ASCII));
		assertTrue(pdf.length > 10_000, "PDF phải nhúng font và mã vạch");
		PdfContent content = PdfContent.of(pdf).isVietnameseA4();
		content.has("OMEGA BOOK", "\"Hãy xem sách như là một loại Vitamin\"", "HÓA ĐƠN THANH TOÁN",
				"Số hóa đơn: HD141220260001", "Ngày tạo: 14/12/2026 15:04:00", "Nhân viên: Lê Hoàng Khang",
				"Khách hàng: Trương Văn Tâm", "VAT", "Số lượng", "Tổng tiền", "1. Sách",
				"KM: Giảm 15% sách - Hàng khuyến mãi, không đổi trả", "100.000 ₫", "85.000 ₫", "170.000 ₫",
				"2. Bút", "20.000 ₫", "Tổng tiền: 190.000 ₫", "Chiết khấu đơn: 0 ₫", "Thanh toán: 190.000 ₫",
				"Hình thức thanh toán: Tiền mặt", "Tiền khách đưa: 200.000 ₫", "Tiền trả lại: 10.000 ₫",
				"Điểm tích lũy: +1900", "Hàng khuyến mãi ghi \"không đổi trả\" chỉ được đổi khi lỗi",
				"Cảm ơn quý khách. Hẹn gặp lại");
		content.lacks("Voucher");
		assertEquals(1, content.pages);
		assertEquals(List.of("HD141220260001"), content.barcodes, "mã vạch số hoá đơn cuối hoá đơn");
	}

	@Test
	void notesPromotionAndNonReturnableLine() {
		assertEquals("KM: Giảm 15% sách - Hàng khuyến mãi, không đổi trả", BillPdf.promotionNote(
				new BillLineDto("SP1", "Sách", 2, 100_000, 10, 30_000, 170_000, "Giảm 15% sách", false)));
		assertEquals("KM: Giảm 15% sách", BillPdf.promotionNote(
				new BillLineDto("SP1", "Sách", 2, 100_000, 10, 30_000, 170_000, "Giảm 15% sách", true)));
	}

	@Test
	void formatsVietnameseCurrency() {
		assertEquals("190.000 ₫", Money.vnd(190_000).replace(' ', ' '));
	}

	@Test
	void voucherLineOnlyWhenBillUsedVoucher() {
		BillDto without = bill(null, 0);
		BillDto with = bill("TET26-K7QM-8XPA-R", 30_000);

		assertEquals(null, BillPdf.voucherLine(without));
		assertEquals("Voucher TET26-K7QM-8XPA-R: -30.000 ₫",
				BillPdf.voucherLine(with).replaceAll("[\\u00a0\\u202f]", " "));
	}

	@Test
	void writesPdfForBillWithVoucher() throws Exception {
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		BillPdf.write(bill("TET26-K7QM-8XPA-R", 30_000), Letterhead.DEFAULT, out);

		assertEquals("%PDF", new String(out.toByteArray(), 0, 4, StandardCharsets.US_ASCII));
		PdfContent content = PdfContent.of(out.toByteArray()).isVietnameseA4();
		content.has("Khách hàng: Khách lẻ", "Tổng tiền: 200.000 ₫", "Voucher TET26-K7QM-8XPA-R: -30.000 ₫",
				"Thanh toán: 170.000 ₫", "Tiền trả lại: 30.000 ₫").lacks("Điểm tích lũy", "không đổi trả");
		assertEquals(List.of("HD151220260001"), content.barcodes);
	}

	static BillDto bill(String voucherCode, double voucherDiscount) {
		return new BillDto("HD151220260001", LocalDateTime.of(2026, 12, 15, 9, 0), "NV1", "Lê Hoàng Khang",
				"OmegaBook", null,
				new CustomerDto("KH0", "Khách lẻ", null, 0, CustomerRank.NOTHING, true, Gender.MALE, null, null),
				List.of(new BillLineDto("SP1", "Sách", 1, 200_000, 10, 0, 200_000, null, true)),
				200_000, null, 0, 200_000 - voucherDiscount, PaymentMethod.CASH, 200_000, voucherDiscount, 0,
				voucherCode, voucherDiscount);
	}
}
