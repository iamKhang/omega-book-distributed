package com.omegabook.server.catalog.imports;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Iterator;
import java.util.Locale;

import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageReadParam;
import javax.imageio.ImageReader;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageInputStream;
import javax.imageio.stream.ImageOutputStream;
import javax.imageio.stream.MemoryCacheImageInputStream;
import javax.imageio.stream.MemoryCacheImageOutputStream;

import org.springframework.http.MediaType;

import com.omegabook.server.catalog.ImageFormats;
import com.omegabook.server.catalog.ProductImageService;

/**
 * Kiểm tra ảnh lấy ra từ file Excel theo đúng quy tắc ảnh sản phẩm (V10): JPEG, PNG hoặc GIF nhận theo nội dung (magic
 * bytes), tối đa {@code omega.catalog.max-image-bytes} (5 MB), đọc được kích thước ở phần đầu file, tối đa 40 megapixel.
 * Ảnh có cạnh dài hơn {@code omega.product-import.max-image-edge} (1.600 px) được thu nhỏ về đúng cạnh đó và lưu JPEG
 * chất lượng {@code jpeg-quality} (0,85); ảnh nhỏ hơn giữ nguyên.
 */
final class ImportPictures {

	/** Cùng giới hạn với ảnh sản phẩm thêm tay. */
	static final long MAX_PIXELS = ProductImageService.MAX_PIXELS;

	/** Ảnh đã kiểm tra (và có thể đã thu nhỏ). */
	record Checked(byte[] data, MediaType type, int width, int height, boolean resized) {
	}

	private final long maxBytes;
	private final int maxEdge;
	private final float jpegQuality;

	ImportPictures(long maxBytes, int maxEdge, float jpegQuality) {
		this.maxBytes = maxBytes;
		this.maxEdge = maxEdge;
		this.jpegQuality = jpegQuality;
	}

	/**
	 * @param formatHint đuôi file Excel gợi ý (emf, bmp, ...) chỉ để báo lỗi dễ hiểu
	 * @throws IllegalArgumentException kèm thông báo tiếng Việt nếu ảnh không dùng được
	 */
	Checked check(byte[] data, String formatHint) {
		if (data == null || data.length == 0) {
			throw new IllegalArgumentException("Ảnh rỗng");
		}
		if (data.length > maxBytes) {
			throw new IllegalArgumentException(tooLarge(data.length, maxBytes));
		}
		MediaType type = ImageFormats.detect(data);
		if (type == null) {
			String format = formatHint == null || formatHint.isBlank() ? ""
					: " (đang là " + formatHint.toUpperCase(Locale.ROOT) + ")";
			throw new IllegalArgumentException("Chỉ nhận ảnh JPEG, PNG hoặc GIF" + format);
		}
		ImageFormats.Dimensions dimensions = ImageFormats.dimensions(data).orElseThrow(
				() -> new IllegalArgumentException("Không đọc được ảnh (file ảnh hỏng hoặc không đúng định dạng)"));
		if (dimensions.pixels() > MAX_PIXELS) {
			throw new IllegalArgumentException("Ảnh quá lớn (" + dimensions.width() + " x " + dimensions.height()
					+ " pixel), tối đa " + MAX_PIXELS / 1_000_000 + " megapixel");
		}
		if (Math.max(dimensions.width(), dimensions.height()) <= maxEdge) {
			return new Checked(data, type, dimensions.width(), dimensions.height(), false);
		}
		return downscale(data, dimensions);
	}

	/**
	 * Thu nhỏ về cạnh dài {@code maxEdge}, lưu JPEG. Giải mã có lấy mẫu thưa (subsampling) để ảnh 40 megapixel không
	 * chiếm vài trăm MB bộ nhớ, rồi thu nhỏ dần từng nửa cho ảnh mịn.
	 */
	private Checked downscale(byte[] data, ImageFormats.Dimensions dimensions) {
		int longEdge = Math.max(dimensions.width(), dimensions.height());
		int width = Math.max(1, (int) Math.round((double) dimensions.width() * maxEdge / longEdge));
		int height = Math.max(1, (int) Math.round((double) dimensions.height() * maxEdge / longEdge));
		BufferedImage source = decode(data, subsampling(longEdge, maxEdge));
		BufferedImage scaled = scale(source, width, height);
		return new Checked(jpeg(scaled), MediaType.IMAGE_JPEG, width, height, true);
	}

	/** Ảnh thu nhỏ để xem trước (cạnh dài {@code size}); ảnh nhỏ hơn trả nguyên. */
	static byte[] thumbnail(byte[] data, int size, float quality) {
		ImageFormats.Dimensions dimensions = ImageFormats.dimensions(data).orElse(null);
		if (dimensions == null || Math.max(dimensions.width(), dimensions.height()) <= size) {
			return data;
		}
		int longEdge = Math.max(dimensions.width(), dimensions.height());
		int width = Math.max(1, (int) Math.round((double) dimensions.width() * size / longEdge));
		int height = Math.max(1, (int) Math.round((double) dimensions.height() * size / longEdge));
		BufferedImage source = decode(data, subsampling(longEdge, size));
		return jpeg(scale(source, width, height), quality);
	}

	/**
	 * Bước lấy mẫu thưa khi giải mã: ảnh giải mã ra có cạnh dài trong khoảng {@code (target, 2 x target]} (đủ mịn để thu
	 * nhỏ tiếp), nên dù ảnh gốc 40 megapixel, ảnh trong bộ nhớ chỉ cỡ (2 x target)^2 điểm ảnh.
	 */
	static int subsampling(int longEdge, int target) {
		return Math.max(1, (longEdge + 2 * target - 1) / (2 * target));
	}

	private static BufferedImage decode(byte[] data, int subsampling) {
		try (ImageInputStream input = new MemoryCacheImageInputStream(new ByteArrayInputStream(data))) {
			Iterator<ImageReader> readers = ImageIO.getImageReaders(input);
			if (!readers.hasNext()) {
				throw new IllegalArgumentException("Không đọc được ảnh");
			}
			ImageReader reader = readers.next();
			try {
				reader.setInput(input, true, true);
				ImageReadParam param = reader.getDefaultReadParam();
				if (subsampling > 1) {
					param.setSourceSubsampling(subsampling, subsampling, 0, 0);
				}
				return reader.read(0, param);
			} finally {
				reader.dispose();
			}
		} catch (IOException | RuntimeException e) {
			// JPEG CMYK, ảnh hỏng phần thân... ImageIO không giải mã được
			throw new IllegalArgumentException("Không thu nhỏ được ảnh (ảnh hỏng hoặc dùng hệ màu CMYK); hãy lưu ảnh "
					+ "lại dạng JPEG RGB hoặc PNG rồi dán lại", e);
		}
	}

	/** Thu nhỏ dần từng nửa (mỗi bước nội suy song tuyến) tới đúng kích thước, nền trắng (JPEG không có độ trong). */
	private static BufferedImage scale(BufferedImage source, int width, int height) {
		BufferedImage current = onWhite(source);
		int w = current.getWidth();
		int h = current.getHeight();
		while (w / 2 >= width && h / 2 >= height) {
			w /= 2;
			h /= 2;
			current = resize(current, w, h);
		}
		return w == width && h == height ? current : resize(current, width, height);
	}

	private static BufferedImage onWhite(BufferedImage source) {
		if (source.getType() == BufferedImage.TYPE_INT_RGB) {
			return source;
		}
		BufferedImage rgb = new BufferedImage(source.getWidth(), source.getHeight(), BufferedImage.TYPE_INT_RGB);
		Graphics2D g = rgb.createGraphics();
		try {
			g.setColor(Color.WHITE);
			g.fillRect(0, 0, rgb.getWidth(), rgb.getHeight());
			g.drawImage(source, 0, 0, null);
		} finally {
			g.dispose();
		}
		return rgb;
	}

	private static BufferedImage resize(BufferedImage source, int width, int height) {
		BufferedImage target = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
		Graphics2D g = target.createGraphics();
		try {
			g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
			g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
			g.drawImage(source, 0, 0, width, height, null);
		} finally {
			g.dispose();
		}
		return target;
	}

	private byte[] jpeg(BufferedImage image) {
		return jpeg(image, jpegQuality);
	}

	static byte[] jpeg(BufferedImage image, float quality) {
		ImageWriter writer = ImageIO.getImageWritersByFormatName("jpeg").next();
		ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		try (ImageOutputStream output = new MemoryCacheImageOutputStream(bytes)) {
			writer.setOutput(output);
			ImageWriteParam param = writer.getDefaultWriteParam();
			param.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
			param.setCompressionQuality(quality);
			writer.write(null, new IIOImage(image, null, null), param);
		} catch (IOException e) {
			throw new IllegalStateException("Không ghi được ảnh JPEG", e);
		} finally {
			writer.dispose();
		}
		return bytes.toByteArray();
	}

	static String tooLarge(long bytes, long maxBytes) {
		return "Ảnh nặng " + megabytes(bytes) + ", tối đa " + megabytes(maxBytes)
				+ " mỗi ảnh; hãy nén hoặc thu nhỏ ảnh rồi dán lại";
	}

	static String megabytes(long bytes) {
		if (bytes % (1024 * 1024) == 0) {
			return bytes / (1024 * 1024) + " MB";
		}
		double mb = bytes / (1024.0 * 1024.0);
		return (mb >= 10 ? String.format(Locale.ROOT, "%.0f", mb) : String.format(Locale.ROOT, "%.1f", mb))
				.replace('.', ',') + " MB";
	}
}
