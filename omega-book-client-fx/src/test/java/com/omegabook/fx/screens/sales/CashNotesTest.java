package com.omegabook.fx.screens.sales;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class CashNotesTest {

	@Test
	void totalFollowsDenominationOrder() {
		int[] counts = new int[CashNotes.VALUES.size()];
		counts[0] = 1; // 500.000
		counts[3] = 2; // 50.000
		counts[9] = 3; // 500
		assertEquals(601_500.0, CashNotes.total(counts));
		assertEquals(0.0, CashNotes.total(new int[CashNotes.VALUES.size()]));
	}

	@Test
	void changeUsesFewestNotes() {
		assertEquals("1 × 50.000", CashNotes.changeBreakdown(50_000));
		assertEquals("1 × 20.000, 1 × 5.000, 1 × 2.000, 1 × 500", CashNotes.changeBreakdown(27_500));
		assertEquals("2 × 200.000, 1 × 50.000", CashNotes.changeBreakdown(450_000));
		assertEquals("", CashNotes.changeBreakdown(0));
		assertEquals("", CashNotes.changeBreakdown(-1_000));
	}

	@Test
	void changeBelowSmallestNoteIsShownAsRemainder() {
		assertEquals("1 × 1.000, còn lẻ 300 ₫", CashNotes.changeBreakdown(1_300).replace(' ', ' '));
	}

	@Test
	void shortcutsMapDigitsToDenominations() {
		assertEquals("Alt+1", CashNotes.shortcut(0));
		assertEquals("Alt+9", CashNotes.shortcut(8));
		assertEquals("Alt+0", CashNotes.shortcut(9));
		assertEquals(0, CashNotes.indexOfDigit(1));
		assertEquals(2, CashNotes.indexOfDigit(3));
		assertEquals(9, CashNotes.indexOfDigit(0));
	}
}
