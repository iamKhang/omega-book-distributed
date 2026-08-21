package com.omegabook.fx.screens.orders;

import java.net.URL;

import javafx.scene.Parent;

/** Stylesheet riêng của nhóm Đơn bán, Đổi trả, Hoàn tiền ({@code screens/orders/orders.css}). */
public final class OrdersStyles {

	private static final String SHEET = sheet();

	private OrdersStyles() {
	}

	private static String sheet() {
		URL url = OrdersStyles.class.getResource("/com/omegabook/fx/screens/orders/orders.css");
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
