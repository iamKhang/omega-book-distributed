package com.omegabook.fx.screens.catalog;

import java.net.URL;

import javafx.scene.Parent;

/** Stylesheet riêng của nhóm Danh mục ({@code screens/catalog/catalog.css}), gắn vào gốc từng màn hình, hộp thoại. */
public final class CatalogStyles {

	private static final String SHEET = sheet();

	private CatalogStyles() {
	}

	private static String sheet() {
		URL url = CatalogStyles.class.getResource("/com/omegabook/fx/screens/catalog/catalog.css");
		return url == null ? null : url.toExternalForm();
	}

	/** Gắn stylesheet (một lần) vào {@code node}; trả lại chính node để dùng gọn. */
	public static <P extends Parent> P apply(P node) {
		if (SHEET != null && !node.getStylesheets().contains(SHEET)) {
			node.getStylesheets().add(SHEET);
		}
		return node;
	}
}
