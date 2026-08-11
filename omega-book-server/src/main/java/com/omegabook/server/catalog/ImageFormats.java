package com.omegabook.server.catalog;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.Iterator;
import java.util.Optional;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import javax.imageio.stream.MemoryCacheImageInputStream;

import org.springframework.http.MediaType;

/**
 * Nhận dạng định dạng ảnh theo vài byte đầu (không tin Content-Type do client khai báo) và đọc kích thước từ phần
 * đầu file. WEBP không nhận vì client Swing (ImageIO) không hiển thị được.
 * <p>
 * Công khai (public) để chức năng nhập sản phẩm từ Excel ({@code catalog.imports}) kiểm tra ảnh theo cùng quy tắc.
 */
public final class ImageFormats {

	/** Kích thước ảnh tính bằng pixel. */
	public record Dimensions(int width, int height) {

		public long pixels() {
			return (long) width * height;
		}
	}

	private ImageFormats() {
	}

	/** @return kiểu ảnh, hoặc {@code null} nếu không phải JPEG/PNG/GIF */
	public static MediaType detect(byte[] data) {
		if (startsWith(data, 0xFF, 0xD8, 0xFF)) {
			return MediaType.IMAGE_JPEG;
		}
		if (startsWith(data, 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A)) {
			return MediaType.IMAGE_PNG;
		}
		if (startsWith(data, 'G', 'I', 'F', '8', '7', 'a') || startsWith(data, 'G', 'I', 'F', '8', '9', 'a')) {
			return MediaType.IMAGE_GIF;
		}
		return null;
	}

	/** Đuôi file lưu trên đĩa cho kiểu ảnh do {@link #detect} trả về. */
	public static String extension(MediaType type) {
		if (MediaType.IMAGE_JPEG.equals(type)) {
			return "jpg";
		}
		if (MediaType.IMAGE_PNG.equals(type)) {
			return "png";
		}
		if (MediaType.IMAGE_GIF.equals(type)) {
			return "gif";
		}
		throw new IllegalArgumentException("Không hỗ trợ kiểu ảnh " + type);
	}

	/**
	 * Đọc chiều rộng, chiều cao của ảnh đầu tiên từ phần đầu file (ImageReader, không giải mã toàn bộ ảnh).
	 *
	 * @return rỗng nếu không đọc được (file hỏng, không phải ảnh, định dạng ImageIO không hỗ trợ)
	 */
	public static Optional<Dimensions> dimensions(byte[] data) {
		if (data == null || data.length == 0) {
			return Optional.empty();
		}
		// Đọc thẳng từ bộ nhớ (ImageIO.createImageInputStream mặc định đệm qua file tạm)
		try (ImageInputStream input = new MemoryCacheImageInputStream(new ByteArrayInputStream(data))) {
			Iterator<ImageReader> readers = ImageIO.getImageReaders(input);
			if (!readers.hasNext()) {
				return Optional.empty();
			}
			ImageReader reader = readers.next();
			try {
				reader.setInput(input, true, true);
				int width = reader.getWidth(0);
				int height = reader.getHeight(0);
				return width > 0 && height > 0 ? Optional.of(new Dimensions(width, height)) : Optional.empty();
			} finally {
				reader.dispose();
			}
		} catch (IOException | RuntimeException e) {
			// ImageIO ném cả IllegalArgumentException, IndexOutOfBoundsException... với dữ liệu hỏng
			return Optional.empty();
		}
	}

	private static boolean startsWith(byte[] data, int... signature) {
		if (data == null || data.length < signature.length) {
			return false;
		}
		for (int i = 0; i < signature.length; i++) {
			if ((data[i] & 0xFF) != signature[i]) {
				return false;
			}
		}
		return true;
	}
}
