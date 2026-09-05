package com.omegabook.client.print;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Locale;

import com.itextpdf.text.DocumentException;

/** Ghi PDF ra file của máy quầy: ghi vào file tạm cạnh đích rồi mới thay thế. */
final class PdfFiles {

	interface Body {
		void write(OutputStream out) throws IOException, DocumentException;
	}

	private PdfFiles() {
	}

	static Path write(Path file, Body body) throws IOException, DocumentException {
		Path absolute = file.toAbsolutePath();
		Files.createDirectories(absolute.getParent());
		Path temp = Files.createTempFile(absolute.getParent(), ".omega-", ".pdf");
		try {
			try (OutputStream out = Files.newOutputStream(temp)) {
				body.write(out);
			}
			Files.move(temp, absolute, StandardCopyOption.REPLACE_EXISTING);
		} finally {
			Files.deleteIfExists(temp);
		}
		return absolute;
	}

	/** Thêm đuôi {@code .pdf} nếu tên file chưa có (không phân biệt hoa thường). */
	static Path withExtension(Path file) {
		String name = file.getFileName().toString();
		return name.toLowerCase(Locale.ROOT).endsWith(".pdf") ? file : file.resolveSibling(name + ".pdf");
	}
}
