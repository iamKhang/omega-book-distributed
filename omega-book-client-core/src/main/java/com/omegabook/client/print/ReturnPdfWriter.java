package com.omegabook.client.print;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.format.DateTimeFormatter;

import com.itextpdf.text.Document;
import com.itextpdf.text.DocumentException;
import com.itextpdf.text.Element;
import com.itextpdf.text.Font;
import com.itextpdf.text.Paragraph;
import com.itextpdf.text.Phrase;
import com.itextpdf.text.pdf.BaseFont;
import com.itextpdf.text.pdf.PdfPCell;
import com.itextpdf.text.pdf.PdfPTable;
import com.itextpdf.text.pdf.PdfWriter;
import com.itextpdf.text.pdf.draw.LineSeparator;
import com.omegabook.common.dto.returns.BankAccount;
import com.omegabook.common.dto.returns.ExchangeLineDto;
import com.omegabook.common.dto.returns.ReturnLineDto;
import com.omegabook.common.dto.returns.ReturnOrderDto;
import com.omegabook.common.enums.RefundStatus;
import com.omegabook.common.enums.ReturnStatus;

/** Phiếu đổi trả giao cho khách (cùng phong cách với {@link BillPdfWriter}). */
public final class ReturnPdfWriter {

	private static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

	private ReturnPdfWriter() {
	}

	public static Path write(ReturnOrderDto order) throws IOException, DocumentException {
		Path directory = BillPdfWriter.defaultDirectory();
		Files.createDirectories(directory);
		Path file = directory.resolve(order.returnOrderId() + ".pdf");
		try (OutputStream out = Files.newOutputStream(file)) {
			write(order, Letterhead.current(), out);
		}
		return file;
	}

	static void write(ReturnOrderDto order, OutputStream out) throws IOException, DocumentException {
		write(order, Letterhead.current(), out);
	}

	static void write(ReturnOrderDto order, Letterhead company, OutputStream out)
			throws IOException, DocumentException {
		Document document = new Document();
		document.setMargins(16, 16, 32, 24);
		PdfWriter writer = PdfWriter.getInstance(document, out);
		writer.setLanguage("VN");
		document.open();
		try {
			BaseFont bf = PdfFonts.unicode();
			Font heading = new Font(bf, 20, Font.BOLD);
			Font subHeading = new Font(bf, 16, Font.BOLD);
			Font italic = new Font(bf, 13, Font.ITALIC);
			Font font = new Font(bf, 13);
			LineSeparator separator = new LineSeparator(font);

			document.add(centered(new Paragraph(company.heading(), heading)));
			BillPdfWriter.addCentered(document, company.legalLine(), font);
			document.add(centered(new Paragraph("PHIẾU " + order.type().displayName().toUpperCase(), subHeading)));
			document.add(separator);
			document.add(new Paragraph("Số phiếu:  " + order.returnOrderId(), font));
			document.add(new Paragraph("Hóa đơn gốc:  " + order.orderId(), font));
			document.add(new Paragraph("Ngày lập:  " + DATE_TIME.format(order.createdAt()), font));
			document.add(new Paragraph("Nhân viên lập:  " + text(order.employeeName()), font));
			document.add(new Paragraph("Khách hàng:  " + order.customer().name() + " - "
					+ text(order.customer().phoneNumber()), font));
			document.add(new Paragraph("Lí do:  " + text(order.reason()), font));
			document.add(new Paragraph("Trạng thái:  " + order.status().displayName()
					+ (order.decidedByName() == null ? "" : " (" + order.decidedByName() + ")"), font));
			document.add(separator);

			document.add(new Paragraph("Sản phẩm khách trả", subHeading));
			PdfPTable returned = table(font, subHeading, "Sản phẩm", "SL", "Nhập kho", "Tiền hoàn");
			for (ReturnLineDto line : order.lines()) {
				returned.addCell(cell(line.productName(), font));
				returned.addCell(cell(Integer.toString(line.quantity()), font));
				returned.addCell(cell(Integer.toString(line.restockQuantity()), font));
				returned.addCell(cell(Money.vnd(line.amount()), font));
			}
			document.add(returned);

			if (!order.exchangeItems().isEmpty()) {
				document.add(new Paragraph("Sản phẩm khách nhận", subHeading));
				PdfPTable exchanged = table(font, subHeading, "Sản phẩm", "SL", "Đơn giá", "Thành tiền");
				for (ExchangeLineDto line : order.exchangeItems()) {
					exchanged.addCell(cell(line.productName(), font));
					exchanged.addCell(cell(Integer.toString(line.quantity()), font));
					exchanged.addCell(cell(Money.vnd(line.unitPrice() - line.unitDiscount()), font));
					exchanged.addCell(cell(Money.vnd(line.lineTotal()), font));
				}
				document.add(exchanged);
			}
			document.add(separator);

			if (!order.legacy()) {
				document.add(new Paragraph("Tiền hàng trả: " + Money.vnd(order.returnValue()), font));
				document.add(new Paragraph("Tiền hàng đổi: " + Money.vnd(order.exchangeValue()), font));
			}
			if (order.amountDue() > 0) {
				document.add(new Paragraph("Khách trả thêm: " + Money.vnd(order.amountDue())
						+ (order.amountDuePaymentMethod() == null ? ""
								: " (" + order.amountDuePaymentMethod().displayName() + ")"),
						subHeading));
			}
			if (order.refund() > 0) {
				document.add(new Paragraph("Tiền hoàn cho khách: " + Money.vnd(order.refund()), subHeading));
				BankAccount bank = order.bankAccount();
				if (bank != null) {
					document.add(new Paragraph("Chuyển khoản tới: " + bank.accountHolder() + " - "
							+ bank.accountNumber() + " - " + bank.bankName(), font));
				}
				document.add(new Paragraph(refundNote(order, company.name()), italic));
			}
			if (order.pointsChange() != 0) {
				document.add(new Paragraph("Điểm tích lũy: " + (order.pointsChange() > 0 ? "+" : "")
						+ order.pointsChange(), font));
			}
			document.add(separator);
			BillPdfWriter.addCentered(document, company.hotlineLine(), font);
		} finally {
			document.close();
		}
	}

	/** Hạn chuyển khoản do server tính theo cài đặt "Hạn hoàn tiền chuyển khoản", không ghi cứng số ngày. */
	static String refundNote(ReturnOrderDto order, String companyName) {
		if (order.refundStatus() == RefundStatus.REFUNDED) {
			return "Đã chuyển khoản ngày " + DATE_TIME.format(order.refundedAt()) + ", mã giao dịch "
					+ text(order.refundReference());
		}
		if (order.status() == ReturnStatus.APPROVED && order.refundDueAt() != null) {
			return companyName + " sẽ chuyển khoản trước " + DATE_TIME.format(order.refundDueAt()) + ".";
		}
		return companyName + " chuyển khoản sau khi phiếu được xác nhận, hạn chuyển khoản ghi trên phiếu đã xác nhận.";
	}

	private static PdfPTable table(Font font, Font header, String... titles) throws DocumentException {
		PdfPTable table = new PdfPTable(titles.length);
		table.setWidthPercentage(100);
		table.setSpacingBefore(6);
		table.setSpacingAfter(8);
		table.setWidths(new float[] { 5, 1, 1.4f, 2 });
		for (String title : titles) {
			table.addCell(cell(title, header));
		}
		return table;
	}

	private static PdfPCell cell(String text, Font font) {
		PdfPCell cell = new PdfPCell(new Phrase(text, font));
		cell.setPadding(4);
		return cell;
	}

	private static Paragraph centered(Paragraph paragraph) {
		paragraph.setAlignment(Element.ALIGN_CENTER);
		return paragraph;
	}

	private static String text(String value) {
		return value == null ? "" : value;
	}
}
