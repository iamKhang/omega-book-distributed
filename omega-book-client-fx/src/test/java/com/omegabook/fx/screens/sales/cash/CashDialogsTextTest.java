package com.omegabook.fx.screens.sales.cash;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.omegabook.client.format.Formats;
import com.omegabook.common.dto.cash.CashSessionDto;
import com.omegabook.common.enums.CashSessionStatus;

/** Câu chữ kết ca: chênh lệch, tóm tắt sau khi kết ca đếm mù. */
class CashDialogsTextTest {

	private static CashSessionDto closed(double counted, double expected, boolean needsReview) {
		return new CashSessionDto("CS0001", "CH01", "Omega", "Q01", "Quầy 1", CashSessionStatus.CLOSED,
				LocalDate.now(), true, LocalDateTime.now(), "NV0001", "An", 500_000, null, null, LocalDateTime.now(),
				"NV0001", "An", "NV0002", "Bình", false, expected, counted, counted - expected, 500_000.0,
				counted - 500_000, null, null, needsReview, null, null, null, null, List.of(), List.of(), List.of());
	}

	@Test
	void varianceWording() {
		assertEquals("Khớp", CashDialogs.varianceText(0.2));
		assertEquals("Thừa " + Formats.money(5_000), CashDialogs.varianceText(5_000.0));
		assertEquals("Thiếu " + Formats.money(5_000), CashDialogs.varianceText(-5_000.0));
		assertEquals("", CashDialogs.varianceText(null));
		assertEquals("+" + Formats.money(1_000), CashDialogs.signed(1_000));
	}

	@Test
	void summaryAfterBlindClose() {
		CashSessionDto session = closed(995_000, 1_000_000, true);
		assertTrue(CashDialogs.hasVariance(session));
		List<String> lines = CashDialogs.closeSummary(session);
		assertEquals("Tiền đếm được: " + Formats.money(995_000), lines.get(0));
		assertEquals("Tiền phải có: " + Formats.money(1_000_000), lines.get(1));
		assertEquals("Chênh lệch: Thiếu " + Formats.money(5_000), lines.get(2));
		assertEquals("Để lại cho ca sau: " + Formats.money(500_000) + ", nộp: " + Formats.money(495_000),
				lines.get(3));
		assertTrue(lines.get(4).startsWith("Chênh lệch vượt ngưỡng"));
		assertFalse(CashDialogs.hasVariance(closed(1_000_000, 1_000_000, false)));
	}
}
