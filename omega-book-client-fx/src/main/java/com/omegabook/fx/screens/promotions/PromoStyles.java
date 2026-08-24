package com.omegabook.fx.screens.promotions;

import java.net.URL;

import javafx.scene.Parent;

/** Stylesheet riêng của nhóm Khuyến mãi và Voucher ({@code screens/promotions/promotions.css}). */
public final class PromoStyles {

	private static final String SHEET = sheet();

	private PromoStyles() {
	}

	private static String sheet() {
		URL url = PromoStyles.class.getResource("/com/omegabook/fx/screens/promotions/promotions.css");
		return url == null ? null : url.toExternalForm();
	}

	/** Gắn stylesheet (một lần) vào {@code node}; trả lại chính node. */
	public static <P extends Parent> P apply(P node) {
		if (SHEET != null && !node.getStylesheets().contains(SHEET)) {
			node.getStylesheets().add(SHEET);
		}
		return node;
	}
}
