package com.omegabook.fx.screens.admin;

import java.net.URL;

import com.omegabook.fx.screens.staff.StaffStyles;

import javafx.scene.Parent;

/**
 * Stylesheet của nhóm Quản trị hệ thống ({@code screens/admin/admin.css}) cộng phần chi tiết, số liệu dùng chung với
 * nhóm Nhân viên ({@link StaffStyles}). Chỉ dùng biến màu {@code -ob-*}.
 */
public final class AdminStyles {

	private static final String SHEET = sheet();

	private AdminStyles() {
	}

	private static String sheet() {
		URL url = AdminStyles.class.getResource("/com/omegabook/fx/screens/admin/admin.css");
		return url == null ? null : url.toExternalForm();
	}

	public static <P extends Parent> P apply(P node) {
		StaffStyles.apply(node);
		if (SHEET != null && !node.getStylesheets().contains(SHEET)) {
			node.getStylesheets().add(SHEET);
		}
		return node;
	}
}
