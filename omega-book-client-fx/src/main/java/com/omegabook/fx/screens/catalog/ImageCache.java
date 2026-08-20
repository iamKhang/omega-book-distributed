package com.omegabook.fx.screens.catalog;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.Callable;

import javafx.scene.image.Image;

/**
 * Bộ nhớ đệm ảnh đã giải mã (ảnh thu nhỏ và ảnh xem lớn) theo khoá. Nội dung của một mã ảnh sản phẩm không bao giờ
 * đổi nên giữ lại được. Có giới hạn số mục (bỏ mục dùng lâu nhất). An toàn khi gọi từ nhiều luồng.
 */
public final class ImageCache {

	/** Một ảnh đã giải mã ở hai cỡ. */
	public record Decoded(Image thumbnail, Image preview) {
	}

	private final Map<String, Decoded> entries;

	public ImageCache(int capacity) {
		entries = new LinkedHashMap<>(32, 0.75f, true) {
			private static final long serialVersionUID = 1L;

			@Override
			protected boolean removeEldestEntry(Map.Entry<String, Decoded> eldest) {
				return size() > capacity;
			}
		};
	}

	public synchronized Decoded get(String key) {
		return entries.get(key);
	}

	public synchronized void put(String key, Decoded value) {
		if (key != null && value != null) {
			entries.put(key, value);
		}
	}

	public synchronized void clear() {
		entries.clear();
	}

	/**
	 * Ảnh đã nhớ, hoặc tải nội dung bằng {@code loader} (gọi server) rồi giải mã ở hai cỡ. <b>Chạy trên luồng nền.</b>
	 *
	 * @return {@code null} nếu không giải mã được
	 */
	public Decoded load(String key, Callable<byte[]> loader, int thumbnail, int preview) throws Exception {
		Decoded cached = get(key);
		if (cached != null) {
			return cached;
		}
		Decoded decoded = decode(loader.call(), thumbnail, preview);
		put(key, decoded);
		return decoded;
	}

	/** Giải mã ở hai cỡ; {@code preview <= 0}: chỉ ảnh thu nhỏ. {@code null} nếu không đọc được. */
	public static Decoded decode(byte[] data, int thumbnail, int preview) {
		Image small = ImageCheck.decode(data, thumbnail);
		if (small == null) {
			return null;
		}
		Image large = preview > 0 ? ImageCheck.decode(data, preview) : small;
		return new Decoded(small, large == null ? small : large);
	}
}
