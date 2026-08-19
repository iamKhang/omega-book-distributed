package com.omegabook.fx.screens.sales;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

class CashSuggestionsTest {

	@Test
	void exactAmountFirstThenRoundedUp() {
		assertEquals(List.of(48_500.0, 49_000.0, 50_000.0, 60_000.0, 100_000.0, 200_000.0, 500_000.0),
				CashSuggestions.forAmount(48_500));
	}

	@Test
	void roundAmountHasNoDuplicates() {
		List<Double> values = CashSuggestions.forAmount(100_000);
		assertEquals(List.of(100_000.0, 200_000.0, 500_000.0), values);
	}

	@Test
	void nothingToPayHasNoSuggestions() {
		assertTrue(CashSuggestions.forAmount(0).isEmpty());
	}

	@Test
	void atMostNine() {
		assertTrue(CashSuggestions.forAmount(123_456).size() <= CashSuggestions.MAX);
		assertEquals(123_456.0, CashSuggestions.forAmount(123_456).get(0));
	}

	@Test
	void labels() {
		assertEquals("50k", CashSuggestions.label(50_000));
		assertEquals("48,5k", CashSuggestions.label(48_500));
		assertEquals("1,2tr", CashSuggestions.label(1_200_000));
		assertEquals("2tr", CashSuggestions.label(2_000_000));
	}

	@Test
	void times1000() {
		assertEquals(50_000.0, CashSuggestions.times1000(50.0));
		assertNull(CashSuggestions.times1000(null));
		assertNull(CashSuggestions.times1000(0.0));
		assertNull(CashSuggestions.times1000(2e9));
	}
}
