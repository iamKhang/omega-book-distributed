package com.omegabook.fx.screens.catalog;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

import javax.imageio.ImageIO;

import com.omegabook.common.dto.catalog.BookDetails;
import com.omegabook.common.dto.catalog.ProductDto;
import com.omegabook.common.dto.common.PageResponse;
import com.omegabook.common.enums.BookCategory;
import com.omegabook.common.enums.BookOrigin;
import com.omegabook.common.enums.ProductKind;

/** Dữ liệu mẫu cho test Danh mục. */
public final class CatalogData {

	/** ISBN hợp lệ (0-306-40615-2 đổi sang ISBN-13). */
	public static final String ISBN = "9780306406157";

	private CatalogData() {
	}

	public static ProductDto book(String id, String name, List<String> imageIds) {
		return new ProductDto(id, name, ProductKind.BOOK, 86000, 5, 10, 3, 50000, !imageIds.isEmpty(), imageIds,
				new BookDetails("Nguyễn Nhật Ánh", "NXB Trẻ", 2020, "Truyện dài", 200, false, "Tiếng Việt", null,
						BookOrigin.LOCAL, BookCategory.LITERATURE),
				null, null, null);
	}

	public static List<ProductDto> books(int count) {
		List<ProductDto> list = new ArrayList<>();
		for (int i = 1; i <= count; i++) {
			list.add(book(String.format("SP%04d", i), "Sách số " + i, List.of()));
		}
		return list;
	}

	/** Một trang của danh sách đã lọc. */
	public static <T> PageResponse<T> page(List<T> all, Predicate<T> filter, Map<String, String> query) {
		List<T> found = all.stream().filter(filter).toList();
		int page = Integer.parseInt(query.getOrDefault("page", "0"));
		int size = Integer.parseInt(query.getOrDefault("size", "50"));
		return LocalPage.of(found, page, size);
	}

	public static byte[] png(int width, int height) {
		BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
		for (int x = 0; x < width; x++) {
			for (int y = 0; y < height; y++) {
				image.setRGB(x, y, (x * 7 + y * 3) & 0xFFFFFF);
			}
		}
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		try {
			ImageIO.write(image, "png", out);
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
		return out.toByteArray();
	}

	public static Path pngFile(Path dir, String name, int width, int height) {
		try {
			return Files.write(dir.resolve(name), png(width, height));
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}
}
