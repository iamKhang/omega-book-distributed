package com.omegabook.fx.screens.inventory;

import java.nio.file.Path;
import java.util.Objects;

import com.omegabook.fx.ui.FileDialogs;

import javafx.scene.Node;

/**
 * Chọn nơi lưu file Excel cho các màn hình Kho. Mặc định là hộp thoại của hệ điều hành; test thay bằng {@link #use}
 * vì không điều khiển được hộp thoại gốc. Chỉ gọi trên luồng JavaFX.
 */
public final class StockFiles {

	/** Cách chọn file; {@code null} khi người dùng huỷ. */
	@FunctionalInterface
	public interface Picker {
		Path saveExcel(Node owner, String suggestedName);
	}

	private static final Picker SYSTEM = FileDialogs::saveExcel;
	private static volatile Picker picker = SYSTEM;

	private StockFiles() {
	}

	public static Path saveExcel(Node owner, String suggestedName) {
		return picker.saveExcel(owner, suggestedName);
	}

	/** Thay cách chọn file (test); {@code null} để về hộp thoại của hệ điều hành. */
	public static void use(Picker value) {
		picker = Objects.requireNonNullElse(value, SYSTEM);
	}
}
