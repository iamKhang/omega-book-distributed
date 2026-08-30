package com.omegabook.client.print;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;

import javax.imageio.ImageIO;

import com.itextpdf.text.BaseColor;
import com.itextpdf.text.Document;
import com.itextpdf.text.DocumentException;
import com.itextpdf.text.Element;
import com.itextpdf.text.Font;
import com.itextpdf.text.Image;
import com.itextpdf.text.PageSize;
import com.itextpdf.text.Paragraph;
import com.itextpdf.text.Rectangle;
import com.itextpdf.text.pdf.BaseFont;
import com.itextpdf.text.pdf.PdfPCell;
import com.itextpdf.text.pdf.PdfPTable;
import com.itextpdf.text.pdf.PdfWriter;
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
public final class VoucherSheetWriter {

	public static final int COLUMNS = 2;
	public static final int ROWS = 4;
	public static final int PER_PAGE = COLUMNS * ROWS;
	/** Câu luôn có trên phiếu (server cũng đặt ở dòng cuối của điều kiện). */
	public static final String NO_CASH = "Không quy đổi thành tiền mặt, phần dư không hoàn lại";
	private static final float MARGIN = 18;

	private VoucherSheetWriter() {
	}

	/** Thêm đuôi {@code .pdf} nếu tên file chưa có. */
	public static Path withExtension(Path file) {
		String name = file.getFileName().toString();
		return name.toLowerCase(Locale.ROOT).endsWith(".pdf") ? file : file.resolveSibling(name + ".pdf");
	}

	public static void write(Path file, VoucherBatchDetailDto batch, List<VoucherCodeDto> codes)
			throws IOException, DocumentException {
		Path absolute = file.toAbsolutePath();
		Path temp = Files.createTempFile(absolute.getParent(), ".omega-voucher-", ".pdf");
		try {
			try (OutputStream out = Files.newOutputStream(temp)) {
				write(batch, codes, Letterhead.current(), out);
			}
			Files.move(temp, absolute, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
		} finally {
			Files.deleteIfExists(temp);
		}
	}

	/**
	 * @param codes các mã cần in (mã đầy đủ, chưa che), theo thứ tự in
	 * @throws IllegalArgumentException không có mã nào hoặc có mã đã bị che
	 */
	public static void write(VoucherBatchDetailDto batch, List<VoucherCodeDto> codes, OutputStream out)
			throws IOException, DocumentException {
		write(batch, codes, Letterhead.current(), out);
	}

	/** Như {@link #write(VoucherBatchDetailDto, List, OutputStream)}, tên doanh nghiệp lấy từ {@code company}. */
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
		writer.setLanguage("VN");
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
			this(new Font(bf, 9, Font.BOLD, BaseColor.GRAY), new Font(bf, 11, Font.BOLD), new Font(bf, 15, Font.BOLD),
					new Font(bf, 13, Font.BOLD), new Font(bf, 7), new Font(bf, 7, Font.BOLD));
		}
	}

	private static PdfPCell voucherCell(VoucherBatchDto batch, VoucherCodeDto code, List<String> terms,
			Letterhead company, Fonts fonts, float height) throws IOException, DocumentException {
		PdfPCell cell = new PdfPCell();
		cell.setFixedHeight(height);
		cell.setPadding(8);
		cell.setBorderColor(BaseColor.LIGHT_GRAY);
		cell.setBorderWidth(0.6f);

		cell.addElement(centered(new Paragraph(company.heading() + " - VOUCHER", fonts.brand())));
		cell.addElement(centered(new Paragraph(batch.name(), fonts.name())));
		cell.addElement(centered(new Paragraph(VoucherText.headline(batch), fonts.headline())));

		Image barcode = Image.getInstance(barcodePng(VoucherCodes.normalize(code.code())));
		barcode.scaleToFit(220, 40);
		barcode.setAlignment(Element.ALIGN_CENTER);
		cell.addElement(barcode);
		cell.addElement(centered(new Paragraph(code.code(), fonts.code())));

		String validity = VoucherText.codeValidity(code);
		if (!validity.isEmpty()) {
			cell.addElement(centered(new Paragraph("Hạn dùng của mã: " + validity, fonts.smallBold())));
		}
		if (code.customerName() != null && !code.customerName().isBlank()) {
			cell.addElement(centered(new Paragraph("Dành cho: " + code.customerName(), fonts.smallBold())));
		}
		Paragraph conditions = new Paragraph();
		conditions.setLeading(8.5f);
		for (String line : terms) {
			conditions.add(new Paragraph("- " + line, line.equals(NO_CASH) ? fonts.smallBold() : fonts.small()));
		}
		cell.addElement(conditions);
		return cell;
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
