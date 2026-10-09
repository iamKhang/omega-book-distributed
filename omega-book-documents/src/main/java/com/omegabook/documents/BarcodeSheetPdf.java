package com.omegabook.documents;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;

import javax.imageio.ImageIO;

import org.openpdf.text.Document;
import org.openpdf.text.DocumentException;
import org.openpdf.text.Font;
import org.openpdf.text.Image;
import org.openpdf.text.Paragraph;
import org.openpdf.text.pdf.BaseFont;
import org.openpdf.text.pdf.PdfPTable;
import org.openpdf.text.pdf.PdfWriter;

import net.sourceforge.barbecue.BarcodeFactory;
import net.sourceforge.barbecue.BarcodeImageHandler;

/** Trang tem mã vạch của một sản phẩm (100 tem, 4 cột), giống chức năng "Tạo file barcode" cũ. */
public final class BarcodeSheetPdf {

	public static final int LABELS = 100;
	private static final int COLUMNS = 4;

	private BarcodeSheetPdf() {
	}

	/** Trang tem của sản phẩm {@code productId} (mã vạch Code 128 của mã sản phẩm). */
	public static void write(String productId, String productName, OutputStream out)
			throws IOException, DocumentException {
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
		Document document = new Document();
		PdfWriter writer = PdfWriter.getInstance(document, out);
		PdfFonts.vietnamese(writer);
		document.open();
		try {
			BaseFont bf = PdfFonts.unicode();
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
