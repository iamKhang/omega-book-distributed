package com.omegabook.server.support;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.zip.CRC32;

import javax.imageio.ImageIO;

/** Ảnh thật (nhỏ) để test: server đọc kích thước từ phần đầu file nên vài byte "giống JPEG" không còn đủ. */
public final class TestImages {

	private TestImages() {
	}

	public static byte[] jpeg(int width, int height) {
		return write("jpg", width, height, BufferedImage.TYPE_INT_RGB);
	}

	public static byte[] png(int width, int height) {
		return write("png", width, height, BufferedImage.TYPE_INT_ARGB);
	}

	public static byte[] gif(int width, int height) {
		return write("gif", width, height, BufferedImage.TYPE_INT_RGB);
	}

	/**
	 * PNG chỉ có phần đầu hợp lệ (chữ ký, IHDR, IEND) khai báo kích thước tuỳ ý, không có dữ liệu điểm ảnh: để test
	 * giới hạn megapixel mà không phải tạo ảnh lớn thật.
	 */
	public static byte[] pngHeader(int width, int height) {
		ByteBuffer ihdr = ByteBuffer.allocate(13).putInt(width).putInt(height)
				.put((byte) 8).put((byte) 2).put((byte) 0).put((byte) 0).put((byte) 0);
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		out.writeBytes(new byte[] { (byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A });
		chunk(out, "IHDR", ihdr.array());
		chunk(out, "IEND", new byte[0]);
		return out.toByteArray();
	}

	private static void chunk(ByteArrayOutputStream out, String type, byte[] data) {
		byte[] typeBytes = type.getBytes(StandardCharsets.US_ASCII);
		CRC32 crc = new CRC32();
		crc.update(typeBytes);
		crc.update(data);
		out.writeBytes(ByteBuffer.allocate(4).putInt(data.length).array());
		out.writeBytes(typeBytes);
		out.writeBytes(data);
		out.writeBytes(ByteBuffer.allocate(4).putInt((int) crc.getValue()).array());
	}

	private static byte[] write(String format, int width, int height, int type) {
		BufferedImage image = new BufferedImage(width, height, type);
		Graphics2D graphics = image.createGraphics();
		try {
			// Màu khác nhau theo kích thước để mỗi ảnh có nội dung khác nhau
			graphics.setColor(new Color((width * 37 + height * 11) % 256, (width * 5) % 256, (height * 13) % 256));
			graphics.fillRect(0, 0, width, height);
		} finally {
			graphics.dispose();
		}
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		try {
			if (!ImageIO.write(image, format, out)) {
				throw new IllegalStateException("ImageIO không ghi được định dạng " + format);
			}
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
		return out.toByteArray();
	}
}
