package com.omegabook.fx.screens.sales;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** Quy tắc máy quét: gõ nhanh liền nhau rồi Enter; ô nhập chữ thì nhường phím cho ô. */
class ScanBufferTest {

	private final ScanBuffer buffer = new ScanBuffer(50);

	private String scan(String text, long start, long step, boolean inTextInput) {
		long time = start;
		for (char c : text.toCharArray()) {
			buffer.typed(c, time, inTextInput);
			time += step;
		}
		return buffer.enter(time, inTextInput);
	}

	@Test
	void fastBarcodeIsRecognised() {
		assertEquals("8935244812345", scan("8935244812345", 1000, 5, false));
		assertEquals("", buffer.pending(), "Enter xoá bộ đệm");
	}

	@Test
	void productCodeAndIsbn10() {
		assertEquals("SP001", scan("sp001", 1000, 5, false));
		assertEquals("893524481X", scan("893524481x", 5000, 5, false));
	}

	@Test
	void slowTypingIsNotAScan() {
		assertNull(scan("8935244812345", 1000, 200, false));
	}

	@Test
	void staleEnterDoesNotSubmitOldDigits() {
		for (char c : "89352448".toCharArray()) {
			buffer.typed(c, 1000, false);
		}
		assertNull(buffer.enter(5000, false), "Enter đến muộn: không phải lần quét");
	}

	@Test
	void textInputGetsEveryKey() {
		assertFalse(buffer.typed('8', 1000, true));
		assertNull(scan("8935244812345", 1000, 5, true));
		assertEquals("", buffer.pending());
	}

	@Test
	void shortOrMixedInputIsIgnored() {
		assertNull(scan("1234", 1000, 5, false), "quá ngắn để là mã vạch");
		assertNull(scan("SP", 2000, 5, false));
		assertFalse(buffer.typed('a', 3000, false));
		assertTrue(buffer.typed('1', 3001, false));
		assertFalse(buffer.typed('q', 3002, false), "chữ sau chuỗi số: không phải mã vạch");
		assertEquals("", buffer.pending());
	}

	@Test
	void tooLongDigitsReset() {
		assertNull(scan("123456789012345", 1000, 5, false));
	}

	@Test
	void codeRecognitionForSearchField() {
		assertTrue(ScanBuffer.looksLikeCode("sp12"));
		assertTrue(ScanBuffer.looksLikeCode("978-604-1-08888-0"));
		assertTrue(ScanBuffer.looksLikeCode("893524481X"));
		assertFalse(ScanBuffer.looksLikeCode("de men"));
		assertFalse(ScanBuffer.looksLikeCode("1234"));
		assertTrue(ScanBuffer.isProductCode(" Sp001 "));
		assertFalse(ScanBuffer.isProductCode("SPA"));
	}

	@Test
	void gapComesFromSystemProperty() {
		String old = System.getProperty(ScanBuffer.MAX_GAP_PROPERTY);
		try {
			System.setProperty(ScanBuffer.MAX_GAP_PROPERTY, "400");
			assertEquals(400, ScanBuffer.fromSystemProperty().maxGapMillis());
			System.setProperty(ScanBuffer.MAX_GAP_PROPERTY, "abc");
			assertEquals(ScanBuffer.DEFAULT_MAX_GAP_MILLIS, ScanBuffer.fromSystemProperty().maxGapMillis());
		} finally {
			if (old == null) {
				System.clearProperty(ScanBuffer.MAX_GAP_PROPERTY);
			} else {
				System.setProperty(ScanBuffer.MAX_GAP_PROPERTY, old);
			}
		}
	}
}
