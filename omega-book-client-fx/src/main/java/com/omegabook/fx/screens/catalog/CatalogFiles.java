package com.omegabook.fx.screens.catalog;

import java.nio.file.Path;
import java.util.List;
import java.util.Objects;

import com.omegabook.client.print.BillPdfWriter;
import com.omegabook.fx.ui.FileDialogs;

import javafx.scene.Node;

/**
 * Chọn file cho các màn hình Danh mục. Mặc định là hộp thoại của hệ điều hành ({@link FileDialogs}); test thay bằng
 * {@link #use(Picker)} vì không điều khiển được hộp thoại gốc. Chọn file chỉ gọi trên luồng JavaFX.
 */
public final class CatalogFiles {

	/** Cách chọn file; {@code null} hoặc danh sách rỗng khi người dùng huỷ. */
	public interface Picker {
		Path saveExcel(Node owner, String suggestedName);

		Path savePdf(Node owner, String suggestedName);

		Path openExcel(Node owner);

		List<Path> openImages(Node owner);

		/**
		 * Mở file vừa tạo bằng ứng dụng mặc định của máy. <b>Gọi từ luồng nền.</b>
		 *
		 * @return {@code false} nếu máy không tự mở được
		 */
		default boolean open(Path file) throws Exception {
			return BillPdfWriter.open(file);
		}
	}

	private static final Picker SYSTEM = new Picker() {
		@Override
		public Path saveExcel(Node owner, String suggestedName) {
			return FileDialogs.saveExcel(owner, suggestedName);
		}

		@Override
		public Path savePdf(Node owner, String suggestedName) {
			return FileDialogs.savePdf(owner, suggestedName);
		}

		@Override
		public Path openExcel(Node owner) {
			return FileDialogs.openExcel(owner);
		}

		@Override
		public List<Path> openImages(Node owner) {
			return FileDialogs.openImages(owner);
		}
	};

	private static volatile Picker picker = SYSTEM;

	private CatalogFiles() {
	}

	public static Picker picker() {
		return picker;
	}

	/** Thay cách chọn file (test); {@code null} để về hộp thoại của hệ điều hành. */
	public static void use(Picker value) {
		picker = Objects.requireNonNullElse(value, SYSTEM);
	}
}
