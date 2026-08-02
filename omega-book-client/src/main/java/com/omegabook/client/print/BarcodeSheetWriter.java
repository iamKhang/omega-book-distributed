package com.omegabook.client.print;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;

import javax.imageio.ImageIO;

import com.itextpdf.text.Document;
import com.itextpdf.text.DocumentException;
import com.itextpdf.text.Font;
import com.itextpdf.text.Image;
import com.itextpdf.text.Paragraph;
import com.itextpdf.text.pdf.BaseFont;
import com.itextpdf.text.pdf.PdfPTable;
import com.itextpdf.text.pdf.PdfWriter;

import net.sourceforge.barbecue.BarcodeFactory;
import net.sourceforge.barbecue.BarcodeImageHandler;

/** Trang tem mã vạch của một sản phẩm (100 tem, 4 cột), giống chức năng "Tạo file barcode" cũ. */
public final class BarcodeSheetWriter {

	public static final int LABELS = 100;
	private static final int COLUMNS = 4;

	private BarcodeSheetWriter() {
	}

	/** Thêm đuôi {@code .pdf} nếu tên file chưa có (bản cũ luôn thêm, kể cả khi người dùng đã gõ). */
	public static Path withExtension(Path file) {
		String name = file.getFileName().toString();
		return name.toLowerCase(Locale.ROOT).endsWith(".pdf") ? file : file.resolveSibling(name + ".pdf");
	}

	public static void write(Path file, String productId, String productName) throws IOException, DocumentException {
		byte[] barcode;
		try {
			ByteArrayOutputStream png = new ByteArrayOutputStream();
			ImageIO.write(BarcodeImageHandler.getImage(BarcodeFactory.createCode128B(productId)), "PNG", png);
			barcode = png.toByteArray();
		} catch (IOException e) {
			throw e;
		} catch (Exception e) {
			throw new IOException("Không tạo được mã vạch cho " + productId, e);
		}
		try (OutputStream out = Files.newOutputStream(file)) {
			Document document = new Document();
			PdfWriter writer = PdfWriter.getInstance(document, out);
			writer.setLanguage("VN");
			document.open();
			try {
				BaseFont bf = BaseFont.createFont(BillPdfWriter.FONT, BaseFont.IDENTITY_H, BaseFont.EMBEDDED);
				document.add(new Paragraph(String.format("Mã sản phẩm:  %s - %s", productId, productName),
						new Font(bf, 12)));
				PdfPTable table = new PdfPTable(COLUMNS);
				table.setSpacingBefore(20);
				table.setWidthPercentage(100);
				table.setSplitRows(true);
				Image image = Image.getInstance(barcode);
				for (int i = 0; i < LABELS; i++) {
					table.addCell(image);
				}
				document.add(table);
			} finally {
				document.close();
			}
		}
	}
}
