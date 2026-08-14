package com.omegabook.client.print;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.omegabook.common.enums.VoucherCodeStatus;

class VoucherTextTest {

	private static String plain(String text) {
		return text.replaceAll("[\\u00a0\\u202f]", " ");
	}

	@Test
	void describesPercentBatch() {
		var batch = VoucherFixtures.percentBatch();

		assertEquals("10%, tối đa 30.000 ₫", plain(VoucherText.discount(batch)));
		assertEquals("Giảm 10% (tối đa 30.000 ₫)", plain(VoucherText.headline(batch)));
		assertEquals("Thành viên từ hạng Vàng", VoucherText.audience(batch));
		assertEquals("Từ 15/12/2026 đến 28/02/2027", VoucherText.validity(batch));
		assertEquals(List.of("Không dùng cùng khuyến mãi hoá đơn (thay khuyến mãi hoá đơn)",
				"Không giảm cho hàng đang giảm giá"), VoucherText.flags(batch));
	}

	@Test
	void describesAmountBatchBoundToCustomer() {
		var batch = VoucherFixtures.amountBatch();

		assertEquals("50.000 ₫", plain(VoucherText.discount(batch)));
		assertEquals("Giảm 50.000 ₫", plain(VoucherText.headline(batch)));
		assertEquals("Mọi khách, mã gắn tên khách", VoucherText.audience(batch));
		assertEquals("30 ngày kể từ ngày phát hành", VoucherText.validity(batch));
	}

	@Test
	void formatsCodeValidityAndNumbers() {
		assertEquals("", VoucherText.codeValidity(VoucherFixtures.code(1, "A", VoucherCodeStatus.NEW, false)));
		assertEquals("15/12/2026 - 14/01/2027",
				VoucherText.codeValidity(VoucherFixtures.code(1, "A", VoucherCodeStatus.ISSUED, false)));
		assertEquals("", VoucherText.format(null));
		assertEquals("01/02/2027", VoucherText.format(LocalDate.of(2027, 2, 1)));
		assertEquals("10", VoucherText.number(10));
		assertEquals("12.5", VoucherText.number(12.5));
	}
}
