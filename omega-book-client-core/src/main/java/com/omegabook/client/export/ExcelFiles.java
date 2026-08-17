package com.omegabook.client.export;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Locale;

import org.apache.poi.ss.usermodel.Workbook;

/**
 * Ghi file Excel an toàn (không phụ thuộc giao diện). Hộp thoại chọn nơi lưu nằm ở từng client: Swing
 * {@code com.omegabook.client.swing.ExcelChooser}, JavaFX {@code com.omegabook.fx.ui.FileDialogs}.
 */
public final class ExcelFiles {

	private ExcelFiles() {
	}

	/**
	 * Ghi {@code workbook} ra {@code file}: ghi vào file tạm cạnh đích rồi mới thay thế, để lỗi giữa chừng không làm
	 * hỏng file cũ. Không đóng {@code workbook}.
	 */
	public static void save(Workbook workbook, Path file) throws IOException {
		Path absolute = file.toAbsolutePath();
		Path temp = Files.createTempFile(absolute.getParent(), ".omega-export-", ".xlsx");
		try {
			try (OutputStream out = Files.newOutputStream(temp)) {
				workbook.write(out);
			}
			Files.move(temp, absolute, StandardCopyOption.REPLACE_EXISTING);
		} finally {
			Files.deleteIfExists(temp);
		}
	}

	/** Thêm đuôi {@code .xlsx} nếu tên file chưa có (không phân biệt hoa thường). */
	public static Path withExtension(Path file) {
		String name = file.getFileName().toString();
		return name.toLowerCase(Locale.ROOT).endsWith(".xlsx") ? file : file.resolveSibling(name + ".xlsx");
	}
}
