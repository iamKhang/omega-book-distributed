package com.omegabook.client.print;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class QrMatrixTest {

	/** Chuỗi VietQR mẫu (dạng EMVCo như payOS trả về, số tài khoản giả). */
	private static final String VIETQR = "00020101021238570010A000000727012700069704220113113366668888020"
			+ "8QRIBFTTA530370454062000005802VN62180814OB TT2212202600016304ABCD";

	@Test
	void sizeMatchesQrVersionAndFinderPatternsArePresent() {
		QrMatrix qr = QrMatrix.encode(VIETQR);
		assertEquals(0, (qr.size() - 21) % 4, "21, 25, 29... ô");
		assertTrue(qr.size() >= 25 && qr.size() <= 57, "cỡ " + qr.size());
		// Ba ô định vị 7x7 ở góc: viền đen, vòng trắng, lõi đen 3x3.
		for (int[] corner : new int[][] { { 0, 0 }, { qr.size() - 7, 0 }, { 0, qr.size() - 7 } }) {
			int cx = corner[0];
			int cy = corner[1];
			for (int i = 0; i < 7; i++) {
				assertTrue(qr.isDark(cx + i, cy));
				assertTrue(qr.isDark(cx + i, cy + 6));
				assertTrue(qr.isDark(cx, cy + i));
				assertTrue(qr.isDark(cx + 6, cy + i));
			}
			assertFalse(qr.isDark(cx + 1, cy + 1));
			assertTrue(qr.isDark(cx + 3, cy + 3));
		}
	}

	@Test
	void sameTextSameMatrixDifferentTextDifferentMatrix() {
		QrMatrix a = QrMatrix.encode(VIETQR);
		QrMatrix b = QrMatrix.encode(VIETQR);
		QrMatrix c = QrMatrix.encode(VIETQR.replace("OB", "OC"));
		boolean same = true;
		boolean differs = c.size() != a.size();
		for (int y = 0; y < a.size(); y++) {
			for (int x = 0; x < a.size(); x++) {
				same &= a.isDark(x, y) == b.isDark(x, y);
				differs |= !differs && a.isDark(x, y) != c.isDark(x, y);
			}
		}
		assertTrue(same);
		assertTrue(differs);
	}

	@Test
	void rejectsEmptyText() {
		assertThrows(IllegalArgumentException.class, () -> QrMatrix.encode(""));
	}
}
