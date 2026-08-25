package com.omegabook.fx.screens.staff;

import java.net.URL;

import javafx.scene.Parent;

/**
 * Stylesheet riêng của nhóm Nhân viên, phân quyền và Quỹ tiền mặt ({@code screens/staff/staff.css}), gắn vào gốc từng màn hình, hộp
 * thoại.
 */
public final class StaffStyles {

	private static final String SHEET = sheet();

	private StaffStyles() {
	}

	private static String sheet() {
		URL url = StaffStyles.class.getResource("/com/omegabook/fx/screens/staff/staff.css");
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
