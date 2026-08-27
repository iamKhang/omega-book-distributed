package com.omegabook.fx.screens.reports;

import java.net.URL;

import javafx.scene.Parent;

/**
 * Stylesheet riêng của nhóm Thống kê ({@code screens/reports/reports.css}: bố cục trang, ô số liệu, màu biểu đồ theo
 * biến {@code -ob-chart-*}), gắn vào gốc từng màn hình, hộp thoại.
 */
public final class ReportStyles {

	private static final String SHEET = sheet();

	private ReportStyles() {
	}

	private static String sheet() {
		URL url = ReportStyles.class.getResource("/com/omegabook/fx/screens/reports/reports.css");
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
