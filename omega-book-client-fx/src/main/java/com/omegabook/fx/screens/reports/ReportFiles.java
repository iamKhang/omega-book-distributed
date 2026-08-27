package com.omegabook.fx.screens.reports;

import java.nio.file.Path;
import java.util.Objects;

import com.omegabook.fx.ui.FileDialogs;

import javafx.scene.Node;

/**
 * Chọn nơi lưu file Excel của các màn hình Thống kê. Mặc định là hộp thoại của hệ điều hành; test thay bằng
 * {@link #use(Picker)}.
 */
public final class ReportFiles {

	/** Cách chọn file; {@code null} khi người dùng huỷ. Gọi trên luồng JavaFX. */
	@FunctionalInterface
	public interface Picker {
		Path saveExcel(Node owner, String suggestedName);
	}

	private static final Picker SYSTEM = FileDialogs::saveExcel;

	private static volatile Picker picker = SYSTEM;

	private ReportFiles() {
	}

	public static Picker picker() {
		return picker;
	}

	/** Thay cách chọn file (test); {@code null} để về hộp thoại của hệ điều hành. */
	public static void use(Picker value) {
		picker = Objects.requireNonNullElse(value, SYSTEM);
	}
}
