package com.omegabook.client.print;

import java.util.Map;

import com.itextpdf.text.pdf.qrcode.ByteMatrix;
import com.itextpdf.text.pdf.qrcode.EncodeHintType;
import com.itextpdf.text.pdf.qrcode.Encoder;
import com.itextpdf.text.pdf.qrcode.ErrorCorrectionLevel;
import com.itextpdf.text.pdf.qrcode.QRCode;
import com.itextpdf.text.pdf.qrcode.WriterException;

/**
 * Mã QR dạng ma trận ô đen / trắng (không gồm viền trắng), để máy quầy tự vẽ mã thanh toán VietQR (PayOS) hay MoMo.
 * Dùng bộ mã hoá QR có sẵn trong iText 5 (bản chuyển từ ZXing), không thêm thư viện.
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
		QRCode code = new QRCode();
		try {
			Encoder.encode(text, ErrorCorrectionLevel.M, Map.of(EncodeHintType.CHARACTER_SET, "UTF-8"), code);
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

	/** Số ô mỗi cạnh (không gồm viền trắng). */
	public int size() {
		return dark.length;
	}

	public boolean isDark(int x, int y) {
		return dark[y][x];
	}
}
