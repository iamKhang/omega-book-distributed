package com.omegabook.documents;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import javax.imageio.ImageIO;

import org.openpdf.text.Document;
import org.openpdf.text.DocumentException;
import org.openpdf.text.Element;
import org.openpdf.text.Font;
import org.openpdf.text.Image;
import org.openpdf.text.PageSize;
import org.openpdf.text.Paragraph;
import org.openpdf.text.Rectangle;
import org.openpdf.text.pdf.BaseFont;
import org.openpdf.text.pdf.ColumnText;
import org.openpdf.text.pdf.PdfPCell;
import org.openpdf.text.pdf.PdfPTable;
import org.openpdf.text.pdf.PdfWriter;

import com.omegabook.common.dto.voucher.VoucherBatchDetailDto;
import com.omegabook.common.dto.voucher.VoucherBatchDto;
import com.omegabook.common.dto.voucher.VoucherCodeDto;
import com.omegabook.common.voucher.VoucherCodes;

import net.sourceforge.barbecue.Barcode;
import net.sourceforge.barbecue.BarcodeFactory;
import net.sourceforge.barbecue.BarcodeImageHandler;

/**
 * Phiếu voucher in trên giấy A4: mỗi trang {@value #PER_PAGE} phiếu (2 cột, 4 hàng), mỗi phiếu có tên đợt, mức giảm,
 * mã, mã vạch Code 128 (thu ngân quét vào ô voucher) và điều kiện dùng mã theo Điều 97 Luật Thương mại (tên chương
 * trình, thời gian, địa bàn, giá trị, điều kiện; "không quy đổi thành tiền mặt, phần dư không hoàn lại").
 */
public final class VoucherSheetPdf {

	public static final int COLUMNS = 2;
	public static final int ROWS = 4;
	public static final int PER_PAGE = COLUMNS * ROWS;
	/** Câu luôn có trên phiếu (server cũng đặt ở dòng cuối của điều kiện). */
	public static final String NO_CASH = "Không quy đổi thành tiền mặt, phần dư không hoàn lại";
	private static final float MARGIN = 18;
	private static final float PADDING = 8;
	/** Khoảng dòng của điều kiện khi in sát cho vừa ô (chữ 7 pt). */
	private static final float TIGHT_LEADING = 8.5f;

	private VoucherSheetPdf() {
	}

	/**
	 * Phiếu voucher của các mã {@code codes}, tên doanh nghiệp lấy từ {@code company}.
	 *
	 * @param codes các mã cần in (mã đầy đủ, chưa che), theo thứ tự in
	 * @throws IllegalArgumentException không có mã nào hoặc có mã đã bị che
	 */
	public static void write(VoucherBatchDetailDto batch, List<VoucherCodeDto> codes, Letterhead company,
			OutputStream out) throws IOException, DocumentException {
		if (codes.isEmpty()) {
			throw new IllegalArgumentException("Không có mã nào để in");
		}
		if (codes.stream().anyMatch(VoucherCodeDto::masked)) {
			throw new IllegalArgumentException("Mã đã bị che, không in được phiếu");
		}
		Document document = new Document(PageSize.A4, MARGIN, MARGIN, MARGIN, MARGIN);
		PdfWriter writer = PdfWriter.getInstance(document, out);
		PdfFonts.vietnamese(writer);
		document.open();
		try {
			BaseFont bf = PdfFonts.unicode();
			Fonts fonts = new Fonts(bf);
			float cellHeight = (PageSize.A4.getHeight() - 2 * MARGIN) / ROWS - 1;
			List<String> terms = terms(batch, company);
			PdfPTable table = new PdfPTable(COLUMNS);
			table.setWidthPercentage(100);
			table.setSplitRows(false);
			for (VoucherCodeDto code : codes) {
				table.addCell(voucherCell(batch.batch(), code, terms, company, fonts, cellHeight));
			}
			// Lấp ô trống của hàng cuối để bảng đủ cột
			for (int i = codes.size() % COLUMNS; i != 0 && i < COLUMNS; i++) {
				PdfPCell empty = new PdfPCell();
				empty.setBorder(Rectangle.NO_BORDER);
				empty.setFixedHeight(cellHeight);
				table.addCell(empty);
			}
			document.add(table);
		} finally {
			document.close();
		}
	}

	/** Số trang cần in {@code count} phiếu. */
	public static int pages(int count) {
		return (count + PER_PAGE - 1) / PER_PAGE;
	}

	/** Điều kiện in trên phiếu: của server (nếu có), luôn kết thúc bằng câu {@link #NO_CASH}. */
	static List<String> terms(VoucherBatchDetailDto batch) {
		return terms(batch, new Letterhead(null));
	}

	static List<String> terms(VoucherBatchDetailDto batch, Letterhead company) {
		List<String> lines = new java.util.ArrayList<>(batch.terms() == null ? List.of() : batch.terms());
		lines.removeIf(line -> line == null || line.isBlank());
		if (lines.isEmpty()) {
			VoucherBatchDto b = batch.batch();
			lines.add("Mức giảm: " + VoucherText.discount(b));
			if (b.minSubtotal() > 0) {
				lines.add("Đơn tối thiểu: " + Money.vnd(b.minSubtotal()));
			}
			lines.add("Đối tượng: " + VoucherText.audience(b));
			lines.add("Hạn dùng: " + VoucherText.validity(b));
			lines.add("Áp dụng tại: " + (batch.allStores() ? "mọi cửa hàng " + company.name()
					: String.join(", ", batch.stores().stream().map(store -> store.name()).toList())));
		}
		boolean hasNoCash = lines.stream()
				.anyMatch(line -> line.toLowerCase(Locale.ROOT).contains("không quy đổi thành tiền mặt"));
		if (!hasNoCash) {
			lines.add(NO_CASH);
		}
		return lines;
	}

	private record Fonts(Font brand, Font name, Font headline, Font code, Font small, Font smallBold) {
		Fonts(BaseFont bf) {
			this(new Font(bf, 9, Font.BOLD, Color.GRAY), new Font(bf, 11, Font.BOLD), new Font(bf, 15, Font.BOLD),
					new Font(bf, 13, Font.BOLD), new Font(bf, 7), new Font(bf, 7, Font.BOLD));
		}
	}

	private static PdfPCell voucherCell(VoucherBatchDto batch, VoucherCodeDto code, List<String> terms,
			Letterhead company, Fonts fonts, float height) throws IOException, DocumentException {
		PdfPCell cell = new PdfPCell();
		cell.setFixedHeight(height);
		cell.setPadding(PADDING);
		cell.setBorderColor(Color.LIGHT_GRAY);
		cell.setBorderWidth(0.6f);

		Image barcode = Image.getInstance(barcodePng(VoucherCodes.normalize(code.code())));
		barcode.scaleToFit(220, 40);
		barcode.setAlignment(Element.ALIGN_CENTER);
		// iText 5 đặt ảnh trong ô xuống dưới phần chân chữ (descent) của dòng tiêu đề phía trên; OpenPDF thì không,
		// nên chừa đúng khoảng đó để mã vạch và các dòng sau nằm ở chỗ cũ.
		barcode.setSpacingBefore(-fonts.headline().getBaseFont().getFontDescriptor(BaseFont.DESCENT,
				fonts.headline().getSize()));

		// Điều kiện in khoảng dòng mặc định (1,5 lần cỡ chữ) như bản in bằng iText 5 trước đây. Nhiều điều kiện quá ô
		// (bản cũ cắt mất các dòng cuối, kể cả câu "Không quy đổi thành tiền mặt...") thì in sát hơn cho vừa.
		float contentWidth = (PageSize.A4.getWidth() - 2 * MARGIN) / COLUMNS - 2 * PADDING;
		float contentHeight = height - 2 * PADDING;
		List<Element> content = content(batch, code, terms, company, fonts, barcode, Float.NaN);
		if (!fits(content(batch, code, terms, company, fonts, barcode, Float.NaN), contentWidth, contentHeight)) {
			content = content(batch, code, terms, company, fonts, barcode, TIGHT_LEADING);
		}
		for (Element element : content) {
			cell.addElement(element);
		}
		return cell;
	}

	/** Nội dung một phiếu; {@code termsLeading} là khoảng dòng của các dòng điều kiện ({@code NaN}: mặc định). */
	private static List<Element> content(VoucherBatchDto batch, VoucherCodeDto code, List<String> terms,
			Letterhead company, Fonts fonts, Image barcode, float termsLeading) {
		List<Element> content = new ArrayList<>();
		content.add(centered(new Paragraph(company.heading() + " - VOUCHER", fonts.brand())));
		content.add(centered(new Paragraph(batch.name(), fonts.name())));
		content.add(centered(new Paragraph(VoucherText.headline(batch), fonts.headline())));
		content.add(barcode);
		content.add(centered(new Paragraph(code.code(), fonts.code())));

		String validity = VoucherText.codeValidity(code);
		if (!validity.isEmpty()) {
			content.add(centered(new Paragraph("Hạn dùng của mã: " + validity, fonts.smallBold())));
		}
		if (code.customerName() != null && !code.customerName().isBlank()) {
			content.add(centered(new Paragraph("Dành cho: " + code.customerName(), fonts.smallBold())));
		}
		// Mỗi điều kiện một đoạn đặt thẳng vào ô (iText 5 giữ khoảng dòng riêng của đoạn con trong một đoạn bọc
		// ngoài; OpenPDF lại áp khoảng dòng của đoạn bọc ngoài, nên không bọc nữa).
		for (String line : terms) {
			content.add(new Paragraph(termsLeading, "- " + line,
					line.equals(NO_CASH) ? fonts.smallBold() : fonts.small()));
		}
		return content;
	}

	/** Thử dàn nội dung vào khung (không vẽ ra): vừa hết thì {@code true}. Chừa 1 pt cho sai số làm tròn. */
	private static boolean fits(List<Element> content, float width, float height) {
		ColumnText column = new ColumnText(null);
		column.setSimpleColumn(0, 0, width, height - 1);
		for (Element element : content) {
			column.addElement(element);
		}
		return (column.go(true) & ColumnText.NO_MORE_TEXT) != 0;
	}

	private static Paragraph centered(Paragraph paragraph) {
		paragraph.setAlignment(Element.ALIGN_CENTER);
		paragraph.setSpacingAfter(1);
		return paragraph;
	}

	private static byte[] barcodePng(String text) throws IOException {
		BufferedImage image;
		try {
			Barcode barcode = BarcodeFactory.createCode128B(text);
			// Mã dạng dễ đọc in riêng bên dưới (có gạch nối)
			barcode.setDrawingText(false);
			barcode.setBarHeight(40);
			image = BarcodeImageHandler.getImage(barcode);
		} catch (Exception e) {
			throw new IOException("Không tạo được mã vạch cho mã voucher", e);
		}
		try (ByteArrayOutputStream png = new ByteArrayOutputStream()) {
			ImageIO.write(image, "PNG", png);
			return png.toByteArray();
		}
	}
}
