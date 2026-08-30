package com.omegabook.client.print;

import java.awt.Desktop;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.format.DateTimeFormatter;

import javax.imageio.ImageIO;

import com.itextpdf.text.BaseColor;
import com.itextpdf.text.Chunk;
import com.itextpdf.text.Document;
import com.itextpdf.text.DocumentException;
import com.itextpdf.text.Element;
import com.itextpdf.text.Font;
import com.itextpdf.text.Image;
import com.itextpdf.text.Paragraph;
import com.itextpdf.text.Phrase;
import com.itextpdf.text.pdf.BaseFont;
import com.itextpdf.text.pdf.PdfPCell;
import com.itextpdf.text.pdf.PdfPTable;
import com.itextpdf.text.pdf.PdfWriter;
import com.itextpdf.text.pdf.draw.LineSeparator;
import com.omegabook.common.dto.sales.BillDto;
import com.omegabook.common.dto.sales.BillLineDto;
import com.omegabook.common.enums.PaymentMethod;

import net.sourceforge.barbecue.Barcode;
import net.sourceforge.barbecue.BarcodeFactory;
import net.sourceforge.barbecue.BarcodeImageHandler;

/**
 * Xuất hóa đơn ra PDF từ dữ liệu server trả về sau khi thanh toán (bố cục giữ như
 * {@code utilities.OrderPrinter} cũ).
 * <p>
 * Khác bản cũ: mỗi hóa đơn một file riêng trong thư mục tạm của hệ điều hành thay vì
 * ghi đè {@code resources/temp/lastOrder.pdf}; địa chỉ cửa hàng lấy theo cửa hàng của
 * nhân viên; thêm dòng điểm tích lũy.
 */
public final class BillPdfWriter {

	private static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ss");

	private BillPdfWriter() {
	}

	public static Path defaultDirectory() {
		return Path.of(System.getProperty("java.io.tmpdir"), "omega-book", "orders");
	}

	/** Ghi hóa đơn ra file PDF và trả về đường dẫn file. */
	public static Path write(BillDto bill) throws IOException, DocumentException {
		Path directory = defaultDirectory();
		Files.createDirectories(directory);
		Path file = directory.resolve(bill.orderId() + ".pdf");
		try (OutputStream out = Files.newOutputStream(file)) {
			write(bill, Letterhead.current(), out);
		}
		return file;
	}

	/** Mở file bằng trình xem PDF mặc định; trả về {@code false} nếu máy không hỗ trợ. */
	public static boolean open(Path file) throws IOException {
		if (!Desktop.isDesktopSupported() || !Desktop.getDesktop().isSupported(Desktop.Action.OPEN)) {
			return false;
		}
		Desktop.getDesktop().open(file.toFile());
		return true;
	}

	static void write(BillDto bill, OutputStream out) throws IOException, DocumentException {
		write(bill, Letterhead.current(), out);
	}

	/**
	 * Đầu hoá đơn: tên, khẩu hiệu, MST của doanh nghiệp; tên, địa chỉ, điện thoại của cửa hàng bán (cửa hàng chưa có
	 * địa chỉ thì in địa chỉ trụ sở). Cuối hoá đơn: hotline, lời chào của doanh nghiệp.
	 */
	static void write(BillDto bill, Letterhead company, OutputStream out) throws IOException, DocumentException {
		Document document = new Document();
		document.setMargins(16, 16, 32, 24);
		PdfWriter writer = PdfWriter.getInstance(document, out);
		writer.setLanguage("VN");
		document.open();
		try {
			BaseFont bf = PdfFonts.unicode();
			Font headingFont = new Font(bf, 20, Font.BOLD);
			Font subHeadingFont = new Font(bf, 18, Font.BOLD);
			Font bold = new Font(bf, 16, Font.BOLD);
			Font italic = new Font(bf, 16, Font.ITALIC);
			Font font = new Font(bf, 16);
			Font strikeThrough = new Font(bf, 16, Font.STRIKETHRU);
			LineSeparator separator = new LineSeparator(font);

			document.add(centered(new Paragraph(company.heading(), headingFont)));
			addCentered(document, company.slogan(), italic);
			addCentered(document, company.legalLine(), font);
			addCentered(document, Letterhead.blank(bill.storeName()) ? null : bill.storeName(), bold);
			addCentered(document, Letterhead.blank(bill.storeAddress()) ? company.address() : bill.storeAddress(),
					bold);
			addCentered(document, Letterhead.blank(bill.storePhone()) ? null : "Điện thoại: " + bill.storePhone(), font);
			document.add(separator);

			document.add(centered(new Paragraph("HÓA ĐƠN THANH TOÁN", subHeadingFont)));
			document.add(separator);

			document.add(new Paragraph("Số hóa đơn:  " + bill.orderId(), font));
			document.add(new Paragraph("Ngày tạo:  " + DATE_TIME.format(bill.orderAt()), font));
			document.add(new Paragraph("Nhân viên:  " + bill.employeeName(), font));
			document.add(new Paragraph("Khách hàng:  " + bill.customer().name(), font));
			document.add(separator);

			PdfPTable table = new PdfPTable(4);
			table.setSpacingBefore(20);
			table.setWidthPercentage(100);
			for (String title : new String[] { "VAT", "Giá", "Số lượng", "Tổng tiền" }) {
				PdfPCell header = new PdfPCell(new Phrase(title, subHeadingFont));
				header.setBackgroundColor(BaseColor.WHITE);
				header.setBorderWidth(1);
				header.setPadding(4);
				table.addCell(header);
			}

			int index = 0;
			for (BillLineDto line : bill.lines()) {
				String name = String.format("%d. %s", ++index, line.productName());
				PdfPCell nameCell;
				if (line.promotionName() == null) {
					nameCell = new PdfPCell(new Phrase(name, font));
				} else {
					nameCell = new PdfPCell();
					nameCell.addElement(new Phrase(name, font));
					nameCell.addElement(new Phrase(promotionNote(line), italic));
				}
				nameCell.setColspan(4);
				table.addCell(nameCell);
				table.addCell(new PdfPCell(new Phrase(formatPercent(line.vat()), font)));

				PdfPCell priceCell;
				if (line.discountAmount() > 0 && line.quantity() > 0) {
					double discountedUnitPrice = line.unitPrice() - line.discountAmount() / line.quantity();
					priceCell = new PdfPCell();
					priceCell.addElement(new Phrase(Money.vnd(line.unitPrice()), strikeThrough));
					priceCell.addElement(new Chunk(Money.vnd(discountedUnitPrice), font));
				} else {
					priceCell = new PdfPCell(new Phrase(Money.vnd(line.unitPrice()), font));
				}
				table.addCell(priceCell);
				table.addCell(new PdfPCell(new Phrase(String.valueOf(line.quantity()), font)));
				table.addCell(new PdfPCell(new Phrase(Money.vnd(line.lineTotal()), font)));
			}
			document.add(table);

			document.add(new Paragraph("Tổng tiền: " + Money.vnd(bill.subTotal()), font));
			String orderPromotion = bill.promotion() == null ? "" : " (" + bill.promotion().promotion().name() + ")";
			document.add(new Paragraph("Chiết khấu đơn: " + Money.vnd(bill.orderDiscount()) + orderPromotion, font));
			String voucherLine = voucherLine(bill);
			if (voucherLine != null) {
				document.add(new Paragraph(voucherLine, font));
			}
			document.add(new Paragraph("Thanh toán: " + Money.vnd(bill.totalDue()), subHeadingFont));
			document.add(separator);

			boolean cash = bill.paymentMethod() == PaymentMethod.CASH;
			document.add(new Paragraph("Hình thức thanh toán: " + bill.paymentMethod().displayName(), font));
			if (cash) {
				document.add(new Paragraph("Tiền khách đưa: " + Money.vnd(bill.moneyGiven()), font));
				document.add(new Paragraph("Tiền trả lại: " + Money.vnd(bill.change()), font));
			}
			if (bill.pointsEarned() > 0) {
				document.add(new Paragraph("Điểm tích lũy: +" + bill.pointsEarned(), font));
			}

			document.add(separator);
			addCentered(document, company.hotlineLine(), bold);
			Paragraph note = centered(new Paragraph(
					"Lưu ý: " + company.name() + " chỉ xuất hóa đơn trong ngày, Quý khách vui lòng liên hệ thu ngân để được hỗ trợ nếu cần in lại hóa đơn."
							+ (bill.lines().stream().anyMatch(line -> !line.returnable())
									? " Hàng khuyến mãi ghi \"không đổi trả\" chỉ được đổi khi lỗi, đổi đúng sản phẩm đó."
									: ""),
					italic));
			note.setIndentationLeft(50);
			note.setIndentationRight(50);
			document.add(note);
			addCentered(document, company.footer(), font);

			Image barcode = Image.getInstance(barcodePng(bill.orderId(), 500, 200));
			barcode.setAlignment(Element.ALIGN_CENTER);
			document.add(barcode);
		} finally {
			document.close();
		}
	}

	private static Paragraph centered(Paragraph paragraph) {
		paragraph.setAlignment(Element.ALIGN_CENTER);
		return paragraph;
	}

	private static String formatPercent(double value) {
		return value == Math.rint(value) ? String.format("%.0f%%", value) : String.format("%.2f%%", value);
	}

	private static byte[] barcodePng(String text, int maxWidth, int maxHeight) throws IOException {
		BufferedImage original;
		try {
			Barcode barcode = BarcodeFactory.createCode128B(text);
			original = BarcodeImageHandler.getImage(barcode);
		} catch (Exception e) {
			throw new IOException("Không tạo được mã vạch cho " + text, e);
		}
		double ratio = Math.min((double) maxWidth / original.getWidth(), (double) maxHeight / original.getHeight());
		int width = Math.max(1, (int) Math.round(original.getWidth() * ratio));
		int height = Math.max(1, (int) Math.round(original.getHeight() * ratio));
		BufferedImage resized = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
		Graphics2D g = resized.createGraphics();
		g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
		g.drawImage(original, 0, 0, width, height, null);
		g.dispose();
		try (ByteArrayOutputStream bytes = new ByteArrayOutputStream()) {
			ImageIO.write(resized, "PNG", bytes);
			return bytes.toByteArray();
		}
	}

	/** Ghi chú dưới tên sản phẩm: chương trình khuyến mãi và (nếu có) "không đổi trả". */
	static String promotionNote(BillLineDto line) {
		return "KM: " + line.promotionName() + (line.returnable() ? "" : " - Hàng khuyến mãi, không đổi trả");
	}

	/**
	 * Dòng voucher trên hoá đơn, nằm giữa chiết khấu đơn và thanh toán.
	 *
	 * @return {@code null} nếu hoá đơn không dùng voucher
	 */
	static String voucherLine(BillDto bill) {
		if (bill.voucherCode() == null && bill.voucherDiscount() <= 0) {
			return null;
		}
		String code = bill.voucherCode() == null ? "" : " " + bill.voucherCode();
		return "Voucher" + code + ": -" + Money.vnd(bill.voucherDiscount());
	}

	/** Thêm một dòng căn giữa; bỏ qua nếu {@code text} trống. */
	static void addCentered(Document document, String text, Font font) throws DocumentException {
		if (text != null && !text.isBlank()) {
			document.add(centered(new Paragraph(text, font)));
		}
	}
}
