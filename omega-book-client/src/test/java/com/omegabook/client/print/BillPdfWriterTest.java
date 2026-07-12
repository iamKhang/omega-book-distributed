package com.omegabook.client.print;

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

class BillPdfWriterTest {

	@Test
	void writesPdfForCashBillWithDiscountedLine() throws Exception {
		CustomerDto customer = new CustomerDto("KH1", "Trương Văn Tâm", "0565970622", 27000, CustomerRank.GOLD, false,
				Gender.MALE, LocalDate.of(1990, 1, 1), "TP HCM");
		BillDto bill = new BillDto("HD141220260001", LocalDateTime.of(2026, 12, 14, 15, 4), "NV1", "Lê Hoàng Khang",
				"OmegaBook", null, customer,
				List.of(new BillLineDto("SP1", "Sách", 2, 100_000, 10, 30_000, 170_000, "Giảm 15% sách", false),
						new BillLineDto("SP2", "Bút", 1, 20_000, 8, 0, 20_000, null, true)),
				190_000, null, 0, 190_000, PaymentMethod.CASH, 200_000, 10_000, 1_900);

		ByteArrayOutputStream out = new ByteArrayOutputStream();
		BillPdfWriter.write(bill, out);

		byte[] pdf = out.toByteArray();
		assertEquals("%PDF", new String(pdf, 0, 4, StandardCharsets.US_ASCII));
		assertTrue(pdf.length > 10_000, "PDF phải nhúng font và mã vạch");
	}

	@Test
	void notesPromotionAndNonReturnableLine() {
		assertEquals("KM: Giảm 15% sách - Hàng khuyến mãi, không đổi trả", BillPdfWriter.promotionNote(
				new BillLineDto("SP1", "Sách", 2, 100_000, 10, 30_000, 170_000, "Giảm 15% sách", false)));
		assertEquals("KM: Giảm 15% sách", BillPdfWriter.promotionNote(
				new BillLineDto("SP1", "Sách", 2, 100_000, 10, 30_000, 170_000, "Giảm 15% sách", true)));
	}

	@Test
	void formatsVietnameseCurrency() {
		assertEquals("190.000 ₫", Money.vnd(190_000).replace(' ', ' '));
	}
}
