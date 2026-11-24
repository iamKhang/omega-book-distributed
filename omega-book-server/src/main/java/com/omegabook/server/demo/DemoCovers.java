package com.omegabook.server.demo;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.GraphicsEnvironment;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.Set;

import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.MemoryCacheImageOutputStream;

/**
 * Vẽ ảnh sản phẩm cho dữ liệu mẫu bằng Java2D: bìa chữ (tên, tác giả, nhà xuất bản) trên nền màu theo thể loại. Không
 * tải ảnh từ đâu, không dùng ảnh bìa thật (có bản quyền). Font: DejaVu có sẵn trong image chạy thật (đủ dấu tiếng
 * Việt); máy không có thì dùng font logic của Java.
 */
final class DemoCovers {

	static final int WIDTH = 600;
	static final int HEIGHT = 900;

	/** Bảng màu theo nhóm: [nền đậm, nền nhạt, nhấn]. */
	private static final int[][] PALETTES = { { 0x1F3A5F, 0x3D6A9E, 0xF2C14E }, { 0x7A1F3D, 0xB5446E, 0xF7E3AF },
			{ 0x14532D, 0x2F855A, 0xFDE68A }, { 0x4A2C6B, 0x7C4DA8, 0xFAD4C0 }, { 0x9A3412, 0xD9692B, 0xFFF1D6 },
			{ 0x0F4C5C, 0x2A8C9E, 0xFFD9A0 }, { 0x3F3F46, 0x71717A, 0xF4D35E }, { 0x1E3A8A, 0x4F6FD0, 0xFDE2E4 },
			{ 0x5B2333, 0x8F4A5E, 0xE8D8C3 }, { 0x2D4A22, 0x5E8C4A, 0xFFE8A3 } };

	private final String serif;
	private final String sans;

	DemoCovers() {
		// Không cần màn hình: máy chủ chạy không giao diện.
		System.setProperty("java.awt.headless", "true");
		Set<String> families = Set
				.of(GraphicsEnvironment.getLocalGraphicsEnvironment().getAvailableFontFamilyNames(Locale.ROOT));
		serif = families.contains("DejaVu Serif") ? "DejaVu Serif" : Font.SERIF;
		sans = families.contains("DejaVu Sans") ? "DejaVu Sans" : Font.SANS_SERIF;
	}

	/**
	 * Bìa sách.
	 *
	 * @param paletteIndex chọn bảng màu (theo thể loại)
	 * @param variant      0 = bìa trước; 1 = bìa sau (giới thiệu); 2 = gáy và thông tin xuất bản
	 */
	byte[] book(String title, String author, String publisher, String categoryName, String detail, int paletteIndex,
			int variant, long seed) {
		int[] palette = PALETTES[Math.floorMod(paletteIndex, PALETTES.length)];
		BufferedImage image = new BufferedImage(WIDTH, HEIGHT, BufferedImage.TYPE_INT_RGB);
		Graphics2D g = graphics(image);
		Random random = new Random(seed);
		Color dark = new Color(palette[0]);
		Color light = new Color(palette[1]);
		Color accent = new Color(palette[2]);
		if (variant == 0) {
			g.setPaint(new GradientPaint(0, 0, dark, WIDTH, HEIGHT, light));
			g.fillRect(0, 0, WIDTH, HEIGHT);
			decorate(g, random, accent);
			g.setColor(accent);
			g.setStroke(new BasicStroke(3f));
			g.drawRect(28, 28, WIDTH - 56, HEIGHT - 56);
			g.setFont(new Font(sans, Font.PLAIN, 24));
			drawCentered(g, author.toUpperCase(Locale.ROOT), 110, WIDTH - 120, 30, 2);
			g.setColor(Color.WHITE);
			drawTitle(g, title, 250, 520);
			g.setColor(accent);
			g.fillRect(WIDTH / 2 - 50, 640, 100, 5);
			g.setFont(new Font(sans, Font.PLAIN, 20));
			drawCentered(g, categoryName, 690, WIDTH - 120, 26, 1);
			g.setColor(Color.WHITE);
			g.setFont(new Font(sans, Font.BOLD, 22));
			drawCentered(g, publisher, 830, WIDTH - 120, 28, 1);
		} else {
			g.setColor(variant == 1 ? new Color(0xFAF7F0) : light);
			g.fillRect(0, 0, WIDTH, HEIGHT);
			g.setColor(dark);
			g.fillRect(0, 0, WIDTH, 150);
			g.fillRect(0, HEIGHT - 110, WIDTH, 110);
			g.setColor(accent);
			g.fillRect(0, 150, WIDTH, 8);
			g.setColor(Color.WHITE);
			g.setFont(new Font(serif, Font.BOLD, 30));
			drawCentered(g, title, 70, WIDTH - 80, 36, 2);
			g.setColor(variant == 1 ? dark : Color.WHITE);
			g.setFont(new Font(serif, Font.ITALIC, 26));
			drawCentered(g, author, 260, WIDTH - 120, 32, 2);
			g.setFont(new Font(sans, Font.PLAIN, 22));
			int y = 380;
			for (String line : detail.split("\n")) {
				y = drawCentered(g, line, y, WIDTH - 140, 30, 3) + 38;
			}
			g.setColor(Color.WHITE);
			g.setFont(new Font(sans, Font.BOLD, 22));
			drawCentered(g, publisher, HEIGHT - 50, WIDTH - 100, 28, 1);
		}
		g.dispose();
		return jpeg(image);
	}

	/** Ảnh văn phòng phẩm: thẻ sản phẩm có tên, thương hiệu, thông số. */
	byte[] stationery(String name, String brand, String typeName, String detail, int paletteIndex, int variant,
			long seed) {
		int[] palette = PALETTES[Math.floorMod(paletteIndex, PALETTES.length)];
		BufferedImage image = new BufferedImage(WIDTH, HEIGHT, BufferedImage.TYPE_INT_RGB);
		Graphics2D g = graphics(image);
		Random random = new Random(seed);
		Color dark = new Color(palette[0]);
		Color light = new Color(palette[1]);
		Color accent = new Color(palette[2]);
		g.setColor(variant == 0 ? new Color(0xF5F5F4) : new Color(0xFFFBEB));
		g.fillRect(0, 0, WIDTH, HEIGHT);
		g.setPaint(new GradientPaint(0, 0, dark, WIDTH, 0, light));
		g.fillRect(0, 0, WIDTH, 220);
		g.setColor(accent);
		g.fillRect(0, 220, WIDTH, 10);
		g.setColor(Color.WHITE);
		g.setFont(new Font(sans, Font.BOLD, 54));
		drawCentered(g, brand, 120, WIDTH - 80, 60, 1);
		// Hình minh hoạ trừu tượng: vài dải màu bo tròn, mỗi sản phẩm một kiểu.
		for (int i = 0; i < 5; i++) {
			int w = 260 + random.nextInt(200);
			int x = (WIDTH - w) / 2 + random.nextInt(60) - 30;
			g.setColor(i % 2 == 0 ? new Color(palette[1] & 0xFFFFFF | 0x33000000, true)
					: new Color(palette[0] & 0xFFFFFF | 0x22000000, true));
			g.fillRoundRect(x, 270 + i * 34, w, 22, 22, 22);
		}
		g.setColor(dark);
		g.setFont(new Font(serif, Font.BOLD, 36));
		int y = drawCentered(g, name, 520, WIDTH - 100, 44, 4);
		g.setColor(new Color(0x57534E));
		g.setFont(new Font(sans, Font.PLAIN, 22));
		y += 40;
		String text = variant == 0 ? typeName : detail;
		for (String line : text.split("\n")) {
			y = drawCentered(g, line, y, WIDTH - 140, 30, 2) + 36;
		}
		g.setColor(dark);
		g.fillRect(0, HEIGHT - 60, WIDTH, 60);
		g.dispose();
		return jpeg(image);
	}

	private static Graphics2D graphics(BufferedImage image) {
		Graphics2D g = image.createGraphics();
		g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
		g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
		g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
		g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
		return g;
	}

	/** Hoạ tiết nền: vòng tròn hoặc dải chéo mờ, khác nhau theo từng sản phẩm. */
	private static void decorate(Graphics2D g, Random random, Color accent) {
		Color faint = new Color(accent.getRed(), accent.getGreen(), accent.getBlue(), 28);
		g.setColor(faint);
		if (random.nextBoolean()) {
			for (int i = 0; i < 6; i++) {
				int r = 80 + random.nextInt(220);
				g.fillOval(random.nextInt(WIDTH) - r / 2, random.nextInt(HEIGHT) - r / 2, r, r);
			}
		} else {
			g.setStroke(new BasicStroke(26f));
			int offset = random.nextInt(120);
			for (int x = -HEIGHT + offset; x < WIDTH; x += 150) {
				g.drawLine(x, HEIGHT, x + HEIGHT, 0);
			}
		}
	}

	/** Tên sách: chữ có chân, tự giảm cỡ cho vừa khung. */
	private void drawTitle(Graphics2D g, String title, int top, int bottom) {
		for (int size = 64; size >= 26; size -= 4) {
			g.setFont(new Font(serif, Font.BOLD, size));
			List<String> lines = wrap(g.getFontMetrics(), title, WIDTH - 110);
			int lineHeight = (int) (size * 1.22);
			if (lines.size() * lineHeight <= bottom - top || size == 26) {
				int y = top + ((bottom - top) - lines.size() * lineHeight) / 2 + size;
				for (String line : lines) {
					int width = g.getFontMetrics().stringWidth(line);
					g.drawString(line, (WIDTH - width) / 2f, y);
					y += lineHeight;
				}
				return;
			}
		}
	}

	/** @return toạ độ y của dòng cuối đã vẽ */
	private static int drawCentered(Graphics2D g, String text, int y, int maxWidth, int lineHeight, int maxLines) {
		List<String> lines = wrap(g.getFontMetrics(), text, maxWidth);
		if (lines.size() > maxLines) {
			lines = new ArrayList<>(lines.subList(0, maxLines));
			lines.set(maxLines - 1, lines.get(maxLines - 1) + "…");
		}
		int at = y;
		for (int i = 0; i < lines.size(); i++) {
			String line = lines.get(i);
			at = y + i * lineHeight;
			g.drawString(line, (WIDTH - g.getFontMetrics().stringWidth(line)) / 2f, at);
		}
		return at;
	}

	private static List<String> wrap(FontMetrics metrics, String text, int maxWidth) {
		List<String> lines = new ArrayList<>();
		StringBuilder current = new StringBuilder();
		for (String word : text.split(" ")) {
			String candidate = current.isEmpty() ? word : current + " " + word;
			if (metrics.stringWidth(candidate) > maxWidth && !current.isEmpty()) {
				lines.add(current.toString());
				current = new StringBuilder(word);
			} else {
				current = new StringBuilder(candidate);
			}
		}
		if (!current.isEmpty()) {
			lines.add(current.toString());
		}
		return lines;
	}

	private static byte[] jpeg(BufferedImage image) {
		ImageWriter writer = ImageIO.getImageWritersByFormatName("jpeg").next();
		try {
			ByteArrayOutputStream out = new ByteArrayOutputStream(96 * 1024);
			try (MemoryCacheImageOutputStream stream = new MemoryCacheImageOutputStream(out)) {
				writer.setOutput(stream);
				ImageWriteParam param = writer.getDefaultWriteParam();
				param.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
				param.setCompressionQuality(0.85f);
				writer.write(null, new IIOImage(image, null, null), param);
			}
			return out.toByteArray();
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		} finally {
			writer.dispose();
		}
	}
}
