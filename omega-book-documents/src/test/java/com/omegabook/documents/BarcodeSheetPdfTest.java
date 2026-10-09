package com.omegabook.documents;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;


class BarcodeSheetPdfTest {

	@TempDir
	Path dir;

	@Test
	void writesBarcodeSheetWithProductHeading() throws Exception {
		Path file = dir.resolve("tem.pdf");
		try (var out = Files.newOutputStream(file)) {
			BarcodeSheetPdf.write("SP11020001", "Sách tiếng Việt", out);
		}

		assertTrue(Files.size(file) > 0);
		PdfContent content = PdfContent.of(Files.readAllBytes(file)).isVietnameseA4()
				.has("Mã sản phẩm: SP11020001 - Sách tiếng Việt");
		assertEquals(1, content.pages, BarcodeSheetPdf.LABELS + " tem vừa một trang");
		// Một ảnh mã vạch dùng lại cho cả 100 tem
		assertEquals(List.of("SP11020001"), content.barcodes);
	}
}
