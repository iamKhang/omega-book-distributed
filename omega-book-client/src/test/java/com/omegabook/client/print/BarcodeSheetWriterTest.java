package com.omegabook.client.print;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.itextpdf.text.pdf.PdfReader;
import com.itextpdf.text.pdf.parser.PdfTextExtractor;

class BarcodeSheetWriterTest {

	@TempDir
	Path dir;

	@Test
	void writesBarcodeSheetWithProductHeading() throws Exception {
		Path file = dir.resolve("tem.pdf");
		BarcodeSheetWriter.write(file, "SP11020001", "Sách tiếng Việt");

		assertTrue(Files.size(file) > 0);
		PdfReader reader = new PdfReader(file.toString());
		try {
			assertTrue(PdfTextExtractor.getTextFromPage(reader, 1).contains("SP11020001 - Sách tiếng Việt"));
		} finally {
			reader.close();
		}
	}

	@Test
	void pdfExtensionIsAddedOnlyWhenMissing() {
		assertEquals("a.pdf", BarcodeSheetWriter.withExtension(Path.of("a")).getFileName().toString());
		assertEquals("b.PDF", BarcodeSheetWriter.withExtension(Path.of("b.PDF")).getFileName().toString());
	}
}
