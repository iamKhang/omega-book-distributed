package com.omegabook.fx.screens.sales;

/**
 * Quy tắc nhận mã quét bằng máy đọc mã vạch ở màn hình Bán hàng (cùng quy tắc với {@code SalesKeyDispatcher} của bản
 * Swing, thêm điều kiện "gõ nhanh").
 * <p>
 * Máy quét hoạt động như bàn phím: gõ liền một chuỗi rồi Enter. Khi con trỏ <b>không</b> ở ô nhập chữ, bộ đệm gom:
 * <ul>
 * <li>mã vạch hàng hoá: 8 tới 14 chữ số (ISBN, EAN, UPC, GTIN), hoặc ISBN-10 kết thúc bằng X;</li>
 * <li>mã sản phẩm: {@code SP} + chữ số.</li>
 * </ul>
 * Các phím phải đến liền nhau (cách nhau không quá {@link #maxGapMillis()}), Enter cũng vậy: chữ số gõ tay chậm hoặc
 * gõ nhầm từ trước không bị ghép vào mã quét sau. Khi con trỏ ở ô nhập (ô tìm, số điện thoại, tiền khách đưa, số
 * lượng, voucher...), mọi phím đi vào ô đó, bộ đệm không gom gì. Chỉ dùng trên luồng JavaFX.
 */
final class ScanBuffer {

	/** Khoảng cách tối đa giữa hai phím của một lần quét, mặc định. Đổi bằng {@code -Domega.scanner.maxGapMillis}. */
	static final long DEFAULT_MAX_GAP_MILLIS = 150;
	static final String MAX_GAP_PROPERTY = "omega.scanner.maxGapMillis";
	/** GTIN-14 dài nhất 14 số; ISBN-10 có X ở cuối. */
	static final int MAX_GOODS_CODE = 14;
	static final int MAX_PRODUCT_CODE = 20;

	private final long maxGapMillis;
	private final StringBuilder buffer = new StringBuilder();
	/** {@link #buffer} đang gom mã vạch chữ số (không phải {@code SP...}). */
	private boolean digits;
	private long lastKeyMillis = -1;

	ScanBuffer(long maxGapMillis) {
		this.maxGapMillis = maxGapMillis;
	}

	/** Khoảng cách tối đa theo thuộc tính hệ thống {@value #MAX_GAP_PROPERTY}, mặc định {@value #DEFAULT_MAX_GAP_MILLIS}. */
	static ScanBuffer fromSystemProperty() {
		long gap = DEFAULT_MAX_GAP_MILLIS;
		String value = System.getProperty(MAX_GAP_PROPERTY);
		if (value != null) {
			try {
				gap = Math.max(1, Long.parseLong(value.trim()));
			} catch (NumberFormatException e) {
				// giữ mặc định
			}
		}
		return new ScanBuffer(gap);
	}

	long maxGapMillis() {
		return maxGapMillis;
	}

	void reset() {
		buffer.setLength(0);
		digits = false;
		lastKeyMillis = -1;
	}

	/** Chuỗi đang gom (cho test). */
	String pending() {
		return buffer.toString();
	}

	/**
	 * Một kí tự được gõ.
	 *
	 * @param inTextInput con trỏ đang ở ô nhập chữ
	 * @return {@code true} nếu kí tự thuộc mã đang quét (không chuyển cho control nào khác)
	 */
	boolean typed(char raw, long nowMillis, boolean inTextInput) {
		if (inTextInput) {
			reset();
			return false;
		}
		if (lastKeyMillis >= 0 && nowMillis - lastKeyMillis > maxGapMillis) {
			reset();
		}
		lastKeyMillis = nowMillis;
		char c = Character.toUpperCase(raw);
		boolean digit = c >= '0' && c <= '9';
		if ((digits || buffer.isEmpty()) && (digit || c == 'X' && digits)) {
			digits = true;
			buffer.append(c);
			if (buffer.length() > MAX_GOODS_CODE) {
				reset();
			}
			return true;
		}
		if (digits) {
			// Chữ cái sau chuỗi số: không phải mã vạch
			buffer.setLength(0);
			digits = false;
		}
		if (c == 'S') {
			buffer.setLength(0);
			buffer.append('S');
			return true;
		}
		if (c == 'P' && "S".contentEquals(buffer)) {
			buffer.append('P');
			return true;
		}
		if (digit && buffer.length() >= 2 && buffer.length() < MAX_PRODUCT_CODE) {
			buffer.append(c);
			return true;
		}
		reset();
		return false;
	}

	/**
	 * Phím Enter.
	 *
	 * @return mã vừa quét (mã sản phẩm, ISBN hoặc mã vạch) để thêm vào giỏ, {@code null} nếu Enter không kết thúc một
	 *         lần quét (để Enter làm việc bình thường của nó)
	 */
	String enter(long nowMillis, boolean inTextInput) {
		boolean stale = lastKeyMillis < 0 || nowMillis - lastKeyMillis > maxGapMillis;
		String code = buffer.toString();
		boolean digitCode = digits;
		reset();
		if (inTextInput || stale) {
			return null;
		}
		if (digitCode ? isGoodsCode(code) : code.length() > 2) {
			return code;
		}
		return null;
	}

	/** Mã vạch hàng hoá: 8 tới 14 chữ số, hoặc ISBN-10 (9 số + X). Server kiểm tra số kiểm tra. */
	static boolean isGoodsCode(String code) {
		return code != null && (code.matches("\\d{8,14}") || code.matches("\\d{9}X"));
	}

	/** Mã gõ tay trông như mã sản phẩm ({@code SP} + chữ số), không phân biệt hoa thường. */
	static boolean isProductCode(String text) {
		return text != null && text.strip().toUpperCase(java.util.Locale.ROOT).matches("SP\\d+");
	}

	/** Chữ gõ ở ô tìm là mã (mã sản phẩm, ISBN, mã vạch) chứ không phải tên sản phẩm. */
	static boolean looksLikeCode(String text) {
		if (text == null) {
			return false;
		}
		String plain = text.strip().replace("-", "").replace(" ", "").toUpperCase(java.util.Locale.ROOT);
		return isProductCode(plain) || plain.matches("\\d{8,14}") || plain.matches("\\d{9}X");
	}
}
