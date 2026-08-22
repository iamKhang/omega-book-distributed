package com.omegabook.fx.screens.inventory;

import java.net.URL;

import javafx.scene.Parent;

/**
 * Stylesheet riêng của nhóm Nhập hàng và Kho ({@code screens/inventory/stock.css}), gắn vào gốc từng màn hình, hộp
 * thoại.
 */
public final class StockStyles {

	private static final String SHEET = sheet();

	private StockStyles() {
	}

	private static String sheet() {
		URL url = StockStyles.class.getResource("/com/omegabook/fx/screens/inventory/stock.css");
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
