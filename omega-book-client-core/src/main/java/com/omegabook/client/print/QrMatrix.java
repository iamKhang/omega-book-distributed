package com.omegabook.client.print;

import java.util.Map;

import com.google.zxing.EncodeHintType;
import com.google.zxing.WriterException;
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel;
import com.google.zxing.qrcode.encoder.ByteMatrix;
import com.google.zxing.qrcode.encoder.Encoder;
import com.google.zxing.qrcode.encoder.QRCode;

/**
 * Mã QR dạng ma trận ô đen / trắng (không gồm viền trắng), để máy quầy tự vẽ mã thanh toán VietQR (PayOS) hay MoMo.
 * Dùng bộ mã hoá QR của ZXing core (Apache 2.0). Trước đây dùng bản chép ZXing nằm trong iText 5; OpenPDF không có
 * bộ mã hoá QR.
 */
public final class QrMatrix {

	/** Viền trắng tối thiểu theo chuẩn QR (số ô mỗi cạnh). */
	public static final int QUIET_ZONE = 4;

	private final boolean[][] dark;

	private QrMatrix(boolean[][] dark) {
		this.dark = dark;
	}

	/**
	 * @param text nội dung (chuỗi VietQR, liên kết MoMo); mức sửa lỗi M như ứng dụng ngân hàng thường in
	 * @throws IllegalArgumentException nội dung trống hoặc quá dài cho mã QR
	 */
	public static QrMatrix encode(String text) {
		if (text == null || text.isEmpty()) {
			throw new IllegalArgumentException("Nội dung mã QR trống");
		}
		QRCode code;
		try {
			// Chuỗi VietQR, liên kết MoMo chỉ có kí tự ASCII: mã hoá mặc định (byte ASCII như nhau), không chèn khối
			// ECI để mọi ứng dụng ngân hàng đều đọc được. Có kí tự ngoài ASCII mới khai báo UTF-8.
			code = ascii(text) ? Encoder.encode(text, ErrorCorrectionLevel.M)
					: Encoder.encode(text, ErrorCorrectionLevel.M, Map.of(EncodeHintType.CHARACTER_SET, "UTF-8"));
		} catch (WriterException | RuntimeException e) {
			throw new IllegalArgumentException("Không tạo được mã QR: " + e.getMessage(), e);
		}
		ByteMatrix matrix = code.getMatrix();
		boolean[][] dark = new boolean[matrix.getHeight()][matrix.getWidth()];
		for (int y = 0; y < matrix.getHeight(); y++) {
			for (int x = 0; x < matrix.getWidth(); x++) {
				dark[y][x] = matrix.get(x, y) == 1;
			}
		}
		return new QrMatrix(dark);
	}

	private static boolean ascii(String text) {
		return text.chars().allMatch(c -> c < 0x80);
	}

	/** Số ô mỗi cạnh (không gồm viền trắng). */
	public int size() {
		return dark.length;
	}

	public boolean isDark(int x, int y) {
		return dark[y][x];
	}
}
