package com.omegabook.client.export;

import java.awt.Component;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;

import javax.swing.JFileChooser;
import javax.swing.JOptionPane;
import javax.swing.filechooser.FileNameExtensionFilter;

/** Hộp thoại chọn nơi lưu file Excel. Chỉ dùng trên EDT. */
public final class ExcelFiles {

	private ExcelFiles() {
	}

	/**
	 * Hỏi người dùng nơi lưu. Tự thêm đuôi {@code .xlsx} khi thiếu và hỏi lại trước khi ghi đè.
	 *
	 * @return đường dẫn đã chọn, hoặc {@code null} nếu người dùng hủy
	 */
	public static Path chooseSaveFile(Component parent, String suggestedName) {
		JFileChooser chooser = new JFileChooser();
		chooser.setDialogTitle("Chọn nơi lưu file Excel");
		chooser.setFileSelectionMode(JFileChooser.FILES_ONLY);
		chooser.setFileFilter(new FileNameExtensionFilter("Excel (*.xlsx)", "xlsx"));
		chooser.setSelectedFile(new File(suggestedName));
		while (chooser.showSaveDialog(parent) == JFileChooser.APPROVE_OPTION) {
			Path file = withExtension(chooser.getSelectedFile().toPath());
			if (!Files.exists(file) || JOptionPane.showConfirmDialog(parent,
					"File " + file.getFileName() + " đã tồn tại. Ghi đè?", "Xác nhận",
					JOptionPane.YES_NO_OPTION) == JOptionPane.YES_OPTION) {
				return file;
			}
		}
		return null;
	}

	/** Thêm đuôi {@code .xlsx} nếu tên file chưa có (không phân biệt hoa thường). */
	public static Path withExtension(Path file) {
		String name = file.getFileName().toString();
		return name.toLowerCase(Locale.ROOT).endsWith(".xlsx") ? file : file.resolveSibling(name + ".xlsx");
	}
}
