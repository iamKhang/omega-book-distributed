package com.omegabook.client.swing;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Dimension;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.zip.CRC32;

import javax.imageio.ImageIO;

import org.junit.jupiter.api.Test;

class ImageFilesTest {

	@Test
	void recognisesJpegPngAndGifByContent() {
		assertTrue(ImageFiles.isSupported(new byte[] { (byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0 }));
		assertTrue(ImageFiles.isSupported(new byte[] { (byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 0 }));
		assertTrue(ImageFiles.isSupported("GIF89a...".getBytes(StandardCharsets.US_ASCII)));
		assertTrue(ImageFiles.isSupported("GIF87a...".getBytes(StandardCharsets.US_ASCII)));
	}

	@Test
	void rejectsOtherContent() {
		assertFalse(ImageFiles.isSupported(null));
		assertFalse(ImageFiles.isSupported(new byte[0]));
		assertFalse(ImageFiles.isSupported("<svg></svg>".getBytes(StandardCharsets.UTF_8)));
		assertFalse(ImageFiles.isSupported(new byte[] { (byte) 0xFF, (byte) 0xD8 }));
	}

	@Test
	void acceptsReadableImagesWithinTheLimits() {
		assertNull(ImageFiles.problem(image("png", 40, 30)));
		assertNull(ImageFiles.problem(image("jpg", 40, 30)));
		assertNull(ImageFiles.problem(image("gif", 40, 30)));
		assertEquals(new Dimension(40, 30), ImageFiles.dimensions(image("png", 40, 30)));
	}

	@Test
	void explainsWhyTheServerWouldRejectAnImage() {
		assertEquals("file rỗng", ImageFiles.problem(new byte[0]));
		assertEquals("không phải ảnh JPEG, PNG hoặc GIF",
				ImageFiles.problem("<svg></svg>".getBytes(StandardCharsets.UTF_8)));
		byte[] tooBig = Arrays.copyOf(image("png", 4, 4), ImageFiles.MAX_BYTES + 1);
		assertEquals("lớn hơn 5 MB", ImageFiles.problem(tooBig));
		// Chỉ có chữ ký JPEG, không có phần đầu ảnh
		assertEquals("không đọc được nội dung ảnh",
				ImageFiles.problem(new byte[] { (byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0, 0 }));
		// 8000 x 6000 = 48 triệu điểm ảnh: chỉ đọc phần đầu nên không cần cả ảnh
		assertEquals("ảnh quá lớn (8000 x 6000 điểm ảnh, tối đa 40 triệu điểm ảnh)",
				ImageFiles.problem(pngHeader(8000, 6000)));
	}

	@Test
	void decodesAndShrinksToTheBoxKeepingTheRatio() {
		BufferedImage large = ImageFiles.decode(image("jpg", 1200, 600), 100, 100);
		assertEquals(100, large.getWidth());
		assertEquals(50, large.getHeight());
		BufferedImage small = ImageFiles.decode(image("png", 30, 60), 100, 100);
		assertEquals(30, small.getWidth());
		assertEquals(60, small.getHeight());
		assertSame(small, ImageFiles.scaleToFit(small, 100, 100));
		assertNull(ImageFiles.decode("không phải ảnh".getBytes(StandardCharsets.UTF_8), 100, 100));
		assertNull(ImageFiles.decode(null, 100, 100));
	}

	private static byte[] image(String format, int width, int height) {
		BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
		image.setRGB(0, 0, 0xFF0000);
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		try {
			assertTrue(ImageIO.write(image, format, out));
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
		return out.toByteArray();
	}

	/** PNG chỉ có phần đầu (IHDR) khai báo kích thước, không có dữ liệu điểm ảnh. */
	private static byte[] pngHeader(int width, int height) {
		ByteBuffer ihdr = ByteBuffer.allocate(17).put("IHDR".getBytes(StandardCharsets.US_ASCII)).putInt(width)
				.putInt(height).put((byte) 8).put((byte) 2).put((byte) 0).put((byte) 0).put((byte) 0);
		CRC32 crc = new CRC32();
		crc.update(ihdr.array());
		return ByteBuffer.allocate(8 + 4 + 17 + 4).put(new byte[] { (byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A })
				.putInt(13).put(ihdr.array()).putInt((int) crc.getValue()).array();
	}
}
