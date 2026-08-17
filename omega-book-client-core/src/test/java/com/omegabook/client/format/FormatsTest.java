package com.omegabook.client.format;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.time.LocalDate;
import java.time.LocalDateTime;

import org.junit.jupiter.api.Test;

import com.omegabook.common.enums.PaymentMethod;

class FormatsTest {

	@Test
	void formatsVietnameseMoneyNumbersAndDates() {
		assertEquals("1.234.000 ₫", Formats.money(1_234_000).replace(' ', ' '));
		assertEquals("", Formats.money((Double) null));
		assertEquals("1.234.000", Formats.plainMoney(1_233_999.6));
		assertEquals("1.234", Formats.number(1234));
		assertEquals("2,5", Formats.decimal(2.5, 1));
		assertEquals("12,5%", Formats.percent(12.5));
		assertEquals("05/01/2026", Formats.date(LocalDate.of(2026, 1, 5)));
		assertEquals("05/01/2026 09:07", Formats.dateTime(LocalDateTime.of(2026, 1, 5, 9, 7)));
		assertEquals("", Formats.date(null));
	}

	@Test
	void parsesWhatCashiersType() {
		assertEquals(1_200_000.0, Formats.parseMoney("1.200.000"));
		assertEquals(1_200_000.0, Formats.parseMoney("1,200,000"));
		assertEquals(1_200_000.0, Formats.parseMoney(" 1200000đ "));
		assertEquals(1_200_000.0, Formats.parseMoney(Formats.money(1_200_000)));
		assertNull(Formats.parseMoney("abc"));
		assertNull(Formats.parseMoney(""));
		assertEquals(1500, Formats.parseInt("1.500"));
		assertNull(Formats.parseInt("1,5x"));
		assertEquals(LocalDate.of(2026, 2, 3), Formats.parseDate("3/2/2026"));
		assertNull(Formats.parseDate("31/02/2026"), "Ngày không có thật");
		assertNull(Formats.parseDate(" "));
	}

	@Test
	void labelsEnumsInVietnamese() {
		assertEquals(PaymentMethod.CASH.displayName(), Formats.label(PaymentMethod.CASH));
		assertEquals("", Formats.label(null));
		assertEquals("x", Formats.label("x"));
	}
}
