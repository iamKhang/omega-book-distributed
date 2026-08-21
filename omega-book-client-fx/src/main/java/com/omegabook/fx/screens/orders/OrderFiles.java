package com.omegabook.fx.screens.orders;

import java.nio.file.Path;
import java.util.Objects;

import com.omegabook.client.print.BillPdfWriter;
import com.omegabook.fx.ui.FileDialogs;

import javafx.scene.Node;

/**
 * Chọn nơi lưu file và mở file vừa tạo cho các màn hình Đơn bán, Đổi trả, Hoàn tiền. Mặc định là hộp thoại của hệ điều
 * hành; test thay bằng {@link #use(Picker)}.
 */
public final class OrderFiles {

	/** Cách chọn file; {@code null} khi người dùng huỷ. */
	public interface Picker {
		/** Chọn nơi lưu file Excel. <b>Gọi trên luồng JavaFX.</b> */
		Path saveExcel(Node owner, String suggestedName);

		/**
		 * Mở file vừa tạo (hoá đơn, phiếu đổi trả PDF) bằng ứng dụng mặc định. <b>Gọi từ luồng nền.</b>
		 *
		 * @return {@code false} nếu máy không tự mở được
		 */
		default boolean open(Path file) throws Exception {
			return BillPdfWriter.open(file);
		}
	}

	private static final Picker SYSTEM = FileDialogs::saveExcel;

	private static volatile Picker picker = SYSTEM;

	private OrderFiles() {
	}

	public static Picker picker() {
		return picker;
	}

	/** Thay cách chọn file (test); {@code null} để về hộp thoại của hệ điều hành. */
	public static void use(Picker value) {
		picker = Objects.requireNonNullElse(value, SYSTEM);
	}
}
