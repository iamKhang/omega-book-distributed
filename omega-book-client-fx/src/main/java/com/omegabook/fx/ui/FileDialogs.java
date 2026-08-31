package com.omegabook.fx.ui;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.prefs.Preferences;

import com.omegabook.client.export.ExcelFiles;
import com.omegabook.fx.theme.Theme;

import javafx.scene.Node;
import javafx.stage.FileChooser;

/**
 * Hộp thoại chọn file (Excel, PDF, ảnh). Nhớ thư mục dùng lần trước theo từng loại file. Ghi file Excel:
 * {@link ExcelFiles#save}. Chỉ dùng trên luồng JavaFX.
 */
public final class FileDialogs {

	private static final FileChooser.ExtensionFilter EXCEL = new FileChooser.ExtensionFilter("Excel (*.xlsx)",
			"*.xlsx");
	private static final FileChooser.ExtensionFilter PDF = new FileChooser.ExtensionFilter("PDF (*.pdf)", "*.pdf");
	private static final FileChooser.ExtensionFilter IMAGES = new FileChooser.ExtensionFilter(
			"Ảnh (*.jpg, *.png, *.gif)", "*.jpg", "*.jpeg", "*.png", "*.gif");

	private static final FileChooser.ExtensionFilter ZIP = new FileChooser.ExtensionFilter("Gói phát hành (*.zip)",
			"*.zip");

	private FileDialogs() {
	}

	/** Chọn nơi lưu file Excel; tự thêm đuôi .xlsx. {@code null} nếu người dùng huỷ. */
	public static Path saveExcel(Node owner, String suggestedName) {
		Path file = save(owner, "Chọn nơi lưu file Excel", suggestedName, EXCEL, "excel");
		return file == null ? null : ExcelFiles.withExtension(file);
	}

	public static Path savePdf(Node owner, String suggestedName) {
		Path file = save(owner, "Chọn nơi lưu file PDF", suggestedName, PDF, "pdf");
		if (file == null) {
			return null;
		}
		String name = file.getFileName().toString();
		return name.toLowerCase(Locale.ROOT).endsWith(".pdf") ? file : file.resolveSibling(name + ".pdf");
	}

	/** Chọn một file Excel để đọc. */
	public static Path openExcel(Node owner) {
		FileChooser chooser = chooser("Chọn file Excel", EXCEL, "excel");
		File file = chooser.showOpenDialog(Ui.window(owner));
		return remember(file, "excel");
	}

	/** Chọn một gói phát hành máy quầy (.zip). */
	public static Path openZip(Node owner) {
		FileChooser chooser = chooser("Chọn gói phát hành", ZIP, "releases");
		return remember(chooser.showOpenDialog(Ui.window(owner)), "releases");
	}

	/** Chọn một hoặc nhiều ảnh. */
	public static List<Path> openImages(Node owner) {
		FileChooser chooser = chooser("Chọn ảnh", IMAGES, "images");
		List<File> files = chooser.showOpenMultipleDialog(Ui.window(owner));
		if (files == null || files.isEmpty()) {
			return List.of();
		}
		remember(files.get(0), "images");
		return files.stream().map(File::toPath).toList();
	}

	private static Path save(Node owner, String title, String suggestedName, FileChooser.ExtensionFilter filter,
			String kind) {
		FileChooser chooser = chooser(title, filter, kind);
		chooser.setInitialFileName(suggestedName);
		return remember(chooser.showSaveDialog(Ui.window(owner)), kind);
	}

	private static FileChooser chooser(String title, FileChooser.ExtensionFilter filter, String kind) {
		FileChooser chooser = new FileChooser();
		chooser.setTitle(title);
		chooser.getExtensionFilters().add(filter);
		String last = preferences().get("dir." + kind, null);
		if (last != null && Files.isDirectory(Path.of(last))) {
			chooser.setInitialDirectory(new File(last));
		}
		return chooser;
	}

	private static Path remember(File file, String kind) {
		if (file == null) {
			return null;
		}
		File parent = file.getAbsoluteFile().getParentFile();
		if (parent != null) {
			preferences().put("dir." + kind, parent.getPath());
		}
		return file.toPath();
	}

	private static Preferences preferences() {
		return Theme.preferences().node("files");
	}
}
