package com.omegabook.fx.screens.catalog;

import com.omegabook.common.dto.admin.CatalogLimitsDto;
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

import javafx.scene.image.Image;
import javafx.scene.image.PixelFormat;
import javafx.scene.image.WritableImage;

/**
 * Kiểm tra ảnh sản phẩm trước khi gửi lên server (cùng điều kiện server kiểm tra: JPEG, PNG, GIF theo nội dung, tối
 * đa dung lượng theo Cài đặt hệ thống, mặc định 5 MB, và 40 triệu điểm ảnh) và giải mã ảnh thu nhỏ để hiển thị. Ảnh lớn được đọc lấy mẫu thưa ngay khi giải mã nên
 * không tốn bộ nhớ cho cả ảnh gốc. Chạy được trên mọi luồng; nên gọi ở luồng nền.
 */
public final class ImageCheck {

	/** Dung lượng tối đa mặc định của một ảnh (khi chưa lấy được giới hạn từ server). */
	public static final int MAX_BYTES = (int) CatalogLimitsDto.DEFAULT.maxImageBytes();
	/** Số ảnh tối đa mặc định của một sản phẩm (khi chưa lấy được giới hạn từ server). */
	public static final int MAX_IMAGES = CatalogLimitsDto.DEFAULT.maxImagesPerProduct();

	/** Giới hạn hiện hành (Quản trị hệ thống › Cài đặt hệ thống), lấy lại mỗi lần mở biểu mẫu sản phẩm. */
	private static volatile CatalogLimitsDto limits = CatalogLimitsDto.DEFAULT;
	/** Số điểm ảnh tối đa (rộng × cao) server chấp nhận. */
	public static final long MAX_PIXELS = 40_000_000L;

	/** Kích thước ảnh, đọc từ phần đầu file. */
	public record Size(int width, int height) {
	}

	private ImageCheck() {
	}

	/** Dung lượng tối đa của một ảnh theo cài đặt hệ thống. */
	public static int maxBytes() {
		return (int) Math.min(Integer.MAX_VALUE, limits.maxImageBytes());
	}

	/** Số ảnh tối đa của một sản phẩm theo cài đặt hệ thống. */
	public static int maxImages() {
		return limits.maxImagesPerProduct();
	}

	/** Lấy lại giới hạn từ server trên luồng nền; lỗi thì giữ giới hạn đang có (server vẫn kiểm tra lại). */
	public static void refreshLimits(com.omegabook.client.api.OmegaBookApi api) {
		com.omegabook.fx.concurrent.Tasks.call(api::catalogLimits).onSuccess(ImageCheck::useLimits).onError(error -> {
		}).start();
	}

	/** Ghi nhận giới hạn server trả về ({@code null}: giữ nguyên). */
	public static void useLimits(CatalogLimitsDto value) {
		if (value != null && value.maxImageBytes() > 0 && value.maxImagesPerProduct() > 0) {
			limits = value;
		}
	}

	/** Nội dung là ảnh JPEG, PNG hoặc GIF (theo các byte đầu, không theo đuôi file). */
	public static boolean isSupported(byte[] data) {
		return startsWith(data, 0xFF, 0xD8, 0xFF) || startsWith(data, 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A)
				|| startsWith(data, 'G', 'I', 'F', '8', '7', 'a') || startsWith(data, 'G', 'I', 'F', '8', '9', 'a');
	}

	/** Lí do server sẽ từ chối ảnh, {@code null} nếu hợp lệ. */
	public static String problem(byte[] data) {
		if (data == null || data.length == 0) {
			return "file rỗng";
		}
		if (data.length > maxBytes()) {
			return tooLarge();
		}
		if (!isSupported(data)) {
			return "không phải ảnh JPEG, PNG hoặc GIF";
		}
		Size size = size(data);
		if (size == null) {
			return "không đọc được nội dung ảnh";
		}
		if ((long) size.width() * size.height() > MAX_PIXELS) {
			return "ảnh quá lớn (" + size.width() + " x " + size.height() + " điểm ảnh, tối đa "
					+ MAX_PIXELS / 1_000_000 + " triệu điểm ảnh)";
		}
		return null;
	}

	public static String tooLarge() {
		return "lớn hơn " + maxBytes() / (1024 * 1024) + " MB";
	}

	/** Kích thước ảnh (không giải mã cả ảnh), {@code null} nếu không đọc được. */
	public static Size size(byte[] data) {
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
				return new Size(reader.getWidth(0), reader.getHeight(0));
			} finally {
				reader.dispose();
			}
		} catch (IOException | RuntimeException e) {
			return null;
		}
	}

	/**
	 * Giải mã (khung đầu nếu là GIF động) và thu nhỏ vừa khung {@code max} × {@code max}, giữ tỉ lệ.
	 *
	 * @return {@code null} nếu không đọc được
	 */
	public static Image decode(byte[] data, int max) {
		if (data == null || data.length == 0) {
			return null;
		}
		try (ImageInputStream input = new MemoryCacheImageInputStream(new ByteArrayInputStream(data))) {
			Iterator<ImageReader> readers = ImageIO.getImageReaders(input);
			if (readers.hasNext()) {
				ImageReader reader = readers.next();
				try {
					reader.setInput(input, true, true);
					int width = reader.getWidth(0);
					int height = reader.getHeight(0);
					if (width <= 0 || height <= 0 || (long) width * height > MAX_PIXELS) {
						return null;
					}
					ImageReadParam param = reader.getDefaultReadParam();
					int step = Math.max(1, Math.max(width, height) / (max * 2));
					param.setSourceSubsampling(step, step, 0, 0);
					return toFx(fit(reader.read(0, param), max));
				} finally {
					reader.dispose();
				}
			}
		} catch (IOException | RuntimeException e) {
			// Thử bộ giải mã của JavaFX bên dưới (ví dụ JPEG CMYK mà ImageIO không đọc được)
		}
		Image image = new Image(new ByteArrayInputStream(data), max, max, true, true);
		return image.isError() || image.getWidth() <= 0 ? null : image;
	}

	private static BufferedImage fit(BufferedImage image, int max) {
		int width = image.getWidth();
		int height = image.getHeight();
		double scale = Math.min(1.0, Math.min((double) max / width, (double) max / height));
		int targetWidth = Math.max(1, (int) Math.round(width * scale));
		int targetHeight = Math.max(1, (int) Math.round(height * scale));
		BufferedImage result = new BufferedImage(targetWidth, targetHeight, BufferedImage.TYPE_INT_ARGB);
		Graphics2D graphics = result.createGraphics();
		try {
			graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
			graphics.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
			graphics.drawImage(image, 0, 0, targetWidth, targetHeight, null);
		} finally {
			graphics.dispose();
		}
		return result;
	}

	private static Image toFx(BufferedImage image) {
		int width = image.getWidth();
		int height = image.getHeight();
		int[] pixels = image.getRGB(0, 0, width, height, null, 0, width);
		WritableImage result = new WritableImage(width, height);
		result.getPixelWriter().setPixels(0, 0, width, height, PixelFormat.getIntArgbInstance(), pixels, 0, width);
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
