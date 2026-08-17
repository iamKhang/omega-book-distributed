package com.omegabook.fx.ui;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;
import java.util.logging.Logger;

import com.omegabook.client.session.ClientContext;
import com.omegabook.fx.concurrent.FxExecutor;

import javafx.application.Platform;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;

/**
 * Ảnh: ảnh trong jar (classpath, {@code /com/omegabook/fx/images/...}) và ảnh sản phẩm tải từ server. Ảnh sản phẩm
 * được tải và giải mã trên luồng nền, giữ trong bộ nhớ đệm có giới hạn; ô ảnh được dùng lại (bảng, lưới) không bao
 * giờ nhận nhầm ảnh của sản phẩm khác.
 */
public final class Images {

	private static final Logger LOGGER = Logger.getLogger(Images.class.getName());
	private static final String BASE = "/com/omegabook/fx/images/";
	private static final int PRODUCT_CACHE_SIZE = 300;
	private static final String TAG = "ob.image.key";
	private static final Object NO_IMAGE = new Object();

	private static final Map<String, Image> RESOURCES = new ConcurrentHashMap<>();
	private static final Map<String, Object> PRODUCTS = Collections
			.synchronizedMap(new LinkedHashMap<>(64, 0.75f, true) {
				private static final long serialVersionUID = 1L;

				@Override
				protected boolean removeEldestEntry(Map.Entry<String, Object> eldest) {
					return size() > PRODUCT_CACHE_SIZE;
				}
			});

	private Images() {
	}

	/** Ảnh trong jar, ví dụ {@code resource("brand.png")}; {@code null} nếu không có. */
	public static Image resource(String name) {
		return RESOURCES.computeIfAbsent(name, key -> {
			InputStream in = Images.class.getResourceAsStream(BASE + key);
			if (in == null) {
				LOGGER.warning("Không có ảnh " + BASE + key);
				return null;
			}
			try (in) {
				return new Image(in);
			} catch (Exception e) {
				LOGGER.log(Level.WARNING, "Không đọc được ảnh " + key, e);
				return null;
			}
		});
	}

	/**
	 * Hiện ảnh chính của sản phẩm vào {@code view} (thu nhỏ vừa {@code size}). Trong lúc tải, hoặc khi sản phẩm không
	 * có ảnh, {@code view} trống. Gọi trên luồng JavaFX.
	 */
	public static void showProduct(String productId, ImageView view, double size) {
		Ui.requireFxThread();
		String key = productId + "@" + (int) size;
		view.getProperties().put(TAG, key);
		Object cached = PRODUCTS.get(key);
		if (cached instanceof Image image) {
			view.setImage(image);
			return;
		}
		view.setImage(null);
		if (cached == NO_IMAGE || productId == null) {
			return;
		}
		FxExecutor.io().execute(() -> {
			Object loaded;
			try {
				byte[] bytes = ClientContext.api().productImage(productId);
				loaded = bytes == null ? NO_IMAGE
						: new Image(new ByteArrayInputStream(bytes), size, size, true, true);
				if (loaded instanceof Image image && image.isError()) {
					loaded = NO_IMAGE;
				}
			} catch (RuntimeException e) {
				LOGGER.log(Level.FINE, "Không tải được ảnh sản phẩm " + productId, e);
				return;
			}
			PRODUCTS.put(key, loaded);
			Object result = loaded;
			Platform.runLater(() -> {
				if (key.equals(view.getProperties().get(TAG))) {
					view.setImage(result instanceof Image image ? image : null);
				}
			});
		});
	}

	/** Bỏ ảnh đã nhớ của một sản phẩm (sau khi thêm, xoá, đổi thứ tự ảnh). */
	public static void evictProduct(String productId) {
		synchronized (PRODUCTS) {
			PRODUCTS.keySet().removeIf(key -> key.startsWith(productId + "@"));
		}
	}
}
