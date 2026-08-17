package com.omegabook.fx.app;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URL;

import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;

/**
 * Nạp file FXML (Đăng nhập, Trang chủ; sau này Bán hàng) với controller có sẵn. File FXML vẫn khai báo
 * {@code fx:controller} để mở được bằng Scene Builder.
 */
public final class Fxml {

	private Fxml() {
	}

	public static <T extends Parent> T load(Class<?> anchor, String name, Object controller) {
		URL url = anchor.getResource(name);
		if (url == null) {
			throw new IllegalStateException("Không có file " + name + " cạnh " + anchor.getName());
		}
		FXMLLoader loader = new FXMLLoader(url);
		loader.setControllerFactory(type -> {
			if (type.isInstance(controller)) {
				return controller;
			}
			throw new IllegalStateException("Controller " + type.getName() + " không khớp " + controller.getClass());
		});
		try {
			return loader.load();
		} catch (IOException e) {
			throw new UncheckedIOException("Không nạp được " + name, e);
		}
	}
}
