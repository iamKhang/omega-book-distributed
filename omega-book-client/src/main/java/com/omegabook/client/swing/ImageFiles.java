package com.omegabook.client.swing;

import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.Iterator;

import javax.imageio.ImageIO;
import javax.imageio.ImageReadParam;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import javax.imageio.stream.MemoryCacheImageInputStream;
import javax.swing.ImageIcon;

/**
 * Kiểm tra ảnh sản phẩm trước khi gửi lên server (server kiểm tra lại đúng các điều kiện này) và chuẩn bị ảnh để
 * hiển thị.
 */
public final class ImageFiles {

	/** Dung lượng tối đa của một ảnh (mặc định của server: omega.catalog.max-image-bytes). */
	public static final int MAX_BYTES = 5 * 1024 * 1024;
	/** Số ảnh tối đa của một sản phẩm (mặc định của server: omega.catalog.max-images-per-product). */
	public static final int MAX_IMAGES_PER_PRODUCT = 10;
	/** Số điểm ảnh tối đa (rộng x cao) server chấp nhận. */
	public static final long MAX_PIXELS = 40_000_000L;

	private ImageFiles() {
	}

	/** Nội dung là ảnh JPEG, PNG hoặc GIF (nhận dạng theo các byte đầu, không theo đuôi file). */
	public static boolean isSupported(byte[] data) {
		return startsWith(data, 0xFF, 0xD8, 0xFF) // JPEG
				|| startsWith(data, 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A) // PNG
				|| startsWith(data, 'G', 'I', 'F', '8', '7', 'a') || startsWith(data, 'G', 'I', 'F', '8', '9', 'a');
	}

	/**
	 * Lý do server sẽ từ chối ảnh, để báo ngay khi chọn file thay vì lúc lưu.
	 *
	 * @return {@code null} nếu ảnh hợp lệ
	 */
	public static String problem(byte[] data) {
		if (data == null || data.length == 0) {
			return "file rỗng";
		}
		if (data.length > MAX_BYTES) {
			return "lớn hơn " + MAX_BYTES / (1024 * 1024) + " MB";
		}
		if (!isSupported(data)) {
			return "không phải ảnh JPEG, PNG hoặc GIF";
		}
		Dimension size = dimensions(data);
		if (size == null) {
			return "không đọc được nội dung ảnh";
		}
		if ((long) size.width * size.height > MAX_PIXELS) {
			return "ảnh quá lớn (" + size.width + " x " + size.height + " điểm ảnh, tối đa "
					+ MAX_PIXELS / 1_000_000 + " triệu điểm ảnh)";
		}
		return null;
	}

	/** Kích thước ảnh đọc từ phần đầu file (không giải mã cả ảnh), {@code null} nếu không đọc được. */
	public static Dimension dimensions(byte[] data) {
		if (data == null || data.length == 0) {
			return null;
		}
		try (ImageInputStream input = new MemoryCacheImageInputStream(new ByteArrayInputStream(data))) {
			Iterator<ImageReader> readers = ImageIO.getImageReaders(input);
			if (!readers.hasNext()) {
				return null;
			}
			ImageReader reader = readers.next();
			try {
				reader.setInput(input, true, true);
				return new Dimension(reader.getWidth(0), reader.getHeight(0));
			} finally {
				reader.dispose();
			}
		} catch (IOException | RuntimeException e) {
			return null;
		}
	}

	/**
	 * Giải mã ảnh (khung đầu tiên nếu là GIF động) và thu nhỏ vừa khung, giữ đúng tỉ lệ. Ảnh lớn được đọc lấy mẫu
	 * thưa ngay khi giải mã nên không tốn bộ nhớ cho cả ảnh gốc. Chạy ở luồng nền: ảnh lớn giải mã mất thời gian.
	 *
	 * @return {@code null} nếu không đọc được
	 */
	public static BufferedImage decode(byte[] data, int maxWidth, int maxHeight) {
		if (data == null || data.length == 0) {
			return null;
		}
		BufferedImage image = null;
		try (ImageInputStream input = new MemoryCacheImageInputStream(new ByteArrayInputStream(data))) {
			Iterator<ImageReader> readers = ImageIO.getImageReaders(input);
			if (readers.hasNext()) {
				ImageReader reader = readers.next();
				try {
					reader.setInput(input, true, true);
					int step = Math.max(1, Math.min(reader.getWidth(0) / maxWidth, reader.getHeight(0) / maxHeight));
					ImageReadParam param = reader.getDefaultReadParam();
					param.setSourceSubsampling(step, step, 0, 0);
					image = reader.read(0, param);
				} finally {
					reader.dispose();
				}
			}
		} catch (IOException | RuntimeException e) {
			image = null; // ImageIO không đọc được (ví dụ JPEG hệ màu CMYK): thử bộ giải mã của AWT bên dưới
		}
		if (image == null) {
			image = decodeWithToolkit(data);
		}
		return image == null ? null : scaleToFit(image, maxWidth, maxHeight);
	}

	/**
	 * Thu nhỏ ảnh vừa khung, giữ đúng tỉ lệ; ảnh đã nhỏ hơn khung thì giữ nguyên. Thu nhỏ nhiều lần, mỗi lần tối đa
	 * một nửa, để ảnh thu về rất nhỏ vẫn mịn.
	 */
	public static BufferedImage scaleToFit(BufferedImage image, int maxWidth, int maxHeight) {
		double scale = Math.min(1.0,
				Math.min((double) maxWidth / image.getWidth(), (double) maxHeight / image.getHeight()));
		int targetWidth = Math.max(1, (int) Math.round(image.getWidth() * scale));
		int targetHeight = Math.max(1, (int) Math.round(image.getHeight() * scale));
		if (targetWidth == image.getWidth() && targetHeight == image.getHeight()) {
			return image;
		}
		BufferedImage current = image;
		int width = image.getWidth();
		int height = image.getHeight();
		do {
			width = Math.max(targetWidth, width / 2);
			height = Math.max(targetHeight, height / 2);
			current = resize(current, width, height);
		} while (width != targetWidth || height != targetHeight);
		return current;
	}

	private static BufferedImage decodeWithToolkit(byte[] data) {
		ImageIcon icon = new ImageIcon(data);
		if (icon.getIconWidth() <= 0 || icon.getIconHeight() <= 0) {
			return null;
		}
		BufferedImage image = new BufferedImage(icon.getIconWidth(), icon.getIconHeight(),
				BufferedImage.TYPE_INT_ARGB);
		Graphics2D graphics = image.createGraphics();
		try {
			graphics.drawImage(icon.getImage(), 0, 0, null);
		} finally {
			graphics.dispose();
		}
		return image;
	}

	private static BufferedImage resize(BufferedImage source, int width, int height) {
		BufferedImage result = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
		Graphics2D graphics = result.createGraphics();
		try {
			graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
			graphics.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
			graphics.drawImage(source, 0, 0, width, height, null);
		} finally {
			graphics.dispose();
		}
		return result;
	}

	private static boolean startsWith(byte[] data, int... prefix) {
		if (data == null || data.length < prefix.length) {
			return false;
		}
		for (int i = 0; i < prefix.length; i++) {
			if ((data[i] & 0xFF) != prefix[i]) {
				return false;
			}
		}
		return true;
	}
}
