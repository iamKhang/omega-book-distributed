package com.omegabook.client.swing;

import java.awt.Color;
import java.io.File;

import javax.swing.Icon;

import com.formdev.flatlaf.extras.FlatSVGIcon;
import com.formdev.flatlaf.ui.FlatUIUtils;

/**
 * Biểu tượng SVG đổi màu theo giao diện sáng/tối (chép từ {@code utilities.SVGIcon} của thư viện hệ thống cũ khi gỡ
 * thư viện đó).
 */
public final class SVGIcon {

	/** Màu xám của các file SVG trong {@code resources/imgs/}, được thay bằng màu của giao diện. */
	private static final Color SOURCE_COLOR = Color.decode("#969696");
	private static final Color LIGHT_COLOR = FlatUIUtils.getUIColor("Menu.icon.lightColor", Color.white);
	private static final Color DARK_COLOR = FlatUIUtils.getUIColor("Menu.icon.darkColor", Color.white);

	private SVGIcon() {
	}

	public static Icon getSVGIcon(String path) {
		return icon(path, DARK_COLOR, LIGHT_COLOR);
	}

	/** Biểu tượng trên nền màu nhấn (nút chính). */
	public static Icon getPrimarySVGIcon(String path) {
		return icon(path, LIGHT_COLOR, DARK_COLOR);
	}

	private static Icon icon(String path, Color light, Color dark) {
		FlatSVGIcon icon = new FlatSVGIcon(new File(path));
		FlatSVGIcon.ColorFilter filter = new FlatSVGIcon.ColorFilter();
		filter.add(SOURCE_COLOR, light, dark);
		icon.setColorFilter(filter);
		return icon;
	}
}
