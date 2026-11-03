package com.omegabook.documents;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

class MoneyWordsTest {

	@Test
	void readsAmountsTheVietnameseWay() {
		assertEquals("Không đồng", MoneyWords.vnd(0));
		assertEquals("Năm đồng", MoneyWords.vnd(5));
		assertEquals("Mười lăm đồng", MoneyWords.vnd(15));
		assertEquals("Hai mươi mốt đồng", MoneyWords.vnd(21));
		assertEquals("Một trăm lẻ năm đồng", MoneyWords.vnd(105));
		assertEquals("Một nghìn không trăm lẻ năm đồng", MoneyWords.vnd(1_005));
		assertEquals("Năm trăm nghìn đồng", MoneyWords.vnd(500_000));
		assertEquals("Một triệu hai trăm năm mươi nghìn đồng", MoneyWords.vnd(1_250_000));
		assertEquals("Hai triệu năm trăm đồng", MoneyWords.vnd(2_000_500));
		assertEquals("Ba triệu không trăm mười nghìn đồng", MoneyWords.vnd(3_010_000));
		assertEquals("Một tỷ đồng", MoneyWords.vnd(1_000_000_000));
		assertEquals("Mười hai tỷ không trăm lẻ một triệu đồng", MoneyWords.vnd(12_001_000_000L));
		assertThrows(IllegalArgumentException.class, () -> MoneyWords.vnd(-1));
	}
}
