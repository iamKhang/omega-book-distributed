package com.omegabook.fx.screens.promotions;

import java.nio.file.Path;
import java.util.Objects;

import com.omegabook.client.print.BillPdfWriter;
import com.omegabook.fx.ui.FileDialogs;

import javafx.scene.Node;

/**
 * Chọn file và mở file vừa tạo cho Khuyến mãi, Voucher. Mặc định là hộp thoại của hệ điều hành; test thay bằng
 * {@link #use(Picker)} vì không điều khiển được hộp thoại gốc.
 */
public final class PromoFiles {

	/** Cách chọn file; {@code null} khi người dùng huỷ. Các hàm chọn file gọi trên luồng JavaFX. */
	public interface Picker {
		Path saveExcel(Node owner, String suggestedName);

		Path savePdf(Node owner, String suggestedName);

		Path openExcel(Node owner);

		/** Mở file vừa tạo bằng ứng dụng mặc định. <b>Gọi từ luồng nền.</b> {@code false}: máy không tự mở được. */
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
	};

	private static volatile Picker picker = SYSTEM;

	private PromoFiles() {
	}

	public static Picker picker() {
		return picker;
	}

	/** Thay cách chọn file (test); {@code null} để về hộp thoại của hệ điều hành. */
	public static void use(Picker value) {
		picker = Objects.requireNonNullElse(value, SYSTEM);
	}
}
