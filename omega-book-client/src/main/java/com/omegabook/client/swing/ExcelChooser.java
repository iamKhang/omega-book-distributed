package com.omegabook.client.swing;

import java.awt.Component;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;

import javax.swing.JFileChooser;
import javax.swing.JOptionPane;
import javax.swing.filechooser.FileNameExtensionFilter;

import com.omegabook.client.export.ExcelFiles;

/** Hộp thoại chọn nơi lưu file Excel của client Swing (chỉ dùng trên EDT). Ghi file: {@link ExcelFiles#save}. */
public final class ExcelChooser {

	private ExcelChooser() {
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
			Path file = ExcelFiles.withExtension(chooser.getSelectedFile().toPath());
			if (!Files.exists(file) || JOptionPane.showConfirmDialog(parent,
					"File " + file.getFileName() + " đã tồn tại. Ghi đè?", "Xác nhận",
					JOptionPane.YES_NO_OPTION) == JOptionPane.YES_OPTION) {
				return file;
			}
		}
		return null;
	}
}
