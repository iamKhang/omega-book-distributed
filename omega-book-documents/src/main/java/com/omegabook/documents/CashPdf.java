package com.omegabook.documents;

import java.io.IOException;
import java.io.OutputStream;
import java.time.format.DateTimeFormatter;
import java.util.List;

import org.openpdf.text.Document;
import org.openpdf.text.DocumentException;
import org.openpdf.text.Element;
import org.openpdf.text.Font;
import org.openpdf.text.Paragraph;
import org.openpdf.text.Phrase;
import org.openpdf.text.pdf.BaseFont;
import org.openpdf.text.pdf.PdfPCell;
import org.openpdf.text.pdf.PdfPTable;
import org.openpdf.text.pdf.PdfWriter;
import org.openpdf.text.pdf.draw.LineSeparator;

import com.omegabook.common.dto.cash.CashCountLine;
import com.omegabook.common.dto.cash.CashDropDto;
import com.omegabook.common.dto.cash.CashSessionDto;
import com.omegabook.common.dto.cash.CashSessionSummaryDto;
import com.omegabook.common.dto.cash.CashTotalsDto;
import com.omegabook.common.dto.cash.DayCloseDto;

/**
 * Phiếu kết ca thu ngân và phiếu kết toán ngày, in trên máy người lập (bố cục gần mẫu biên bản kiểm kê quỹ 08a-TT:
 * số theo hệ thống, số kiểm kê theo mệnh giá, chênh lệch, lí do, chữ kí).
 */
public final class CashPdf {

	private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");
	private static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

	private CashPdf() {
	}

	public static void write(CashSessionDto session, Letterhead company, OutputStream out)
			throws IOException, DocumentException {
		Fonts fonts = new Fonts();
		Document document = open(out);
		try {
			title(document, fonts, company, "PHIẾU KẾT CA THU NGÂN", session.sessionId());
			document.add(new Paragraph("Cửa hàng:  " + session.storeName() + "    Quầy:  " + session.registerName(),
					fonts.normal));
			document.add(new Paragraph("Ngày làm việc:  " + DATE.format(session.businessDate()), fonts.normal));
			document.add(new Paragraph("Mở ca:  " + session.openedByName() + " lúc " + DATE_TIME.format(session.openedAt())
					+ ", tiền đầu ca " + Money.vnd(session.openingCounted()), fonts.normal));
			if (session.closedAt() != null) {
				document.add(new Paragraph("Kết ca:  " + text(session.closedByName()) + " lúc "
						+ DATE_TIME.format(session.closedAt()) + (session.closedOnBehalf() ? " (kết hộ)" : ""),
						fonts.normal));
				document.add(new Paragraph("Người đồng kiểm:  " + text(session.witnessName()), fonts.normal));
			}
			document.add(fonts.separator());

			CashTotalsDto totals = session.totals();
			if (totals != null) {
				document.add(new Paragraph("Số theo hệ thống", fonts.subHeading));
				PdfPTable system = twoColumns(fonts);
				amountRow(system, fonts, "Tiền đầu ca (đếm lúc mở ca)", session.openingCounted());
				amountRow(system, fonts, "Tiền mặt bán hàng (" + totals.billCount() + " hoá đơn)", totals.cashSales());
				amountRow(system, fonts, "Tiền mặt khách trả thêm khi đổi hàng", totals.cashExchange());
				amountRow(system, fonts, "Đã nộp giữa ca", -totals.drops());
				pettyCashRows(system, fonts, totals, true);
				amountRow(system, fonts, "Tiền phải có", session.expected());
				amountRow(system, fonts, "Thu qua ATM (đối soát máy POS)", totals.atmIn());
				gatewayRows(system, fonts, totals);
				document.add(system);
			}

			if (!session.closingCounts().isEmpty() || session.counted() != null) {
				document.add(new Paragraph("Số kiểm kê theo mệnh giá", fonts.subHeading));
				document.add(countTable(fonts, session.closingCounts()));
				PdfPTable result = twoColumns(fonts);
				amountRow(result, fonts, "Tiền đếm thực tế", session.counted());
				if (session.variance() != null) {
					result.addCell(cell("Chênh lệch", fonts.normal));
					result.addCell(right(varianceText(session.variance()), fonts.bold));
				}
				amountRow(result, fonts, "Để lại trong két cho ca sau", session.keptFloat());
				amountRow(result, fonts, "Tiền nộp khi kết ca", session.handedOver());
				document.add(result);
			}

			if (!session.drops().isEmpty()) {
				document.add(new Paragraph("Nộp tiền giữa ca", fonts.subHeading));
				PdfPTable drops = new PdfPTable(new float[] { 2.2f, 2, 3, 2 });
				drops.setWidthPercentage(100);
				drops.setSpacingBefore(4);
				drops.setSpacingAfter(8);
				for (String header : new String[] { "Phiếu", "Thời gian", "Quản lý xác nhận", "Số tiền" }) {
					drops.addCell(cell(header, fonts.bold));
				}
				for (CashDropDto drop : session.drops()) {
					drops.addCell(cell(drop.dropId(), fonts.normal));
					drops.addCell(cell(DATE_TIME.format(drop.createdAt()), fonts.normal));
					drops.addCell(cell(text(drop.approvedByName()), fonts.normal));
					drops.addCell(right(Money.vnd(drop.amount()), fonts.normal));
				}
				document.add(drops);
			}

			note(document, fonts, "Ghi chú mở ca", session.openingNote());
			note(document, fonts, "Ghi chú kết ca", session.closingNote());
			note(document, fonts, "Lí do chênh lệch", session.explanation());
			if (session.reviewedByName() != null) {
				note(document, fonts, "Quản lý xác nhận (" + session.reviewedByName() + ")", session.reviewNote());
			}
			signatures(document, fonts, "Thu ngân", "Người đồng kiểm", "Quản lý");
		} finally {
			document.close();
		}
	}

	public static void write(DayCloseDto dayClose, Letterhead company, OutputStream out)
			throws IOException, DocumentException {
		Fonts fonts = new Fonts();
		Document document = open(out);
		try {
			title(document, fonts, company, "PHIẾU KẾT TOÁN NGÀY", dayClose.dayCloseId());
			document.add(new Paragraph("Cửa hàng:  " + dayClose.storeName(), fonts.normal));
			document.add(new Paragraph("Ngày làm việc:  " + DATE.format(dayClose.businessDate()), fonts.normal));
			document.add(new Paragraph("Người lập:  " + dayClose.createdByName() + " lúc "
					+ DATE_TIME.format(dayClose.createdAt()), fonts.normal));
			document.add(fonts.separator());

			CashTotalsDto totals = dayClose.totals();
			document.add(new Paragraph("Doanh thu theo phương thức", fonts.subHeading));
			PdfPTable revenue = twoColumns(fonts);
			amountRow(revenue, fonts, "Tiền mặt bán hàng (" + totals.billCount() + " hoá đơn)", totals.cashSales());
			amountRow(revenue, fonts, "Tiền mặt khách trả thêm khi đổi hàng", totals.cashExchange());
			amountRow(revenue, fonts, "ATM bán hàng", totals.atmSales());
			amountRow(revenue, fonts, "ATM khách trả thêm khi đổi hàng", totals.atmExchange());
			gatewayRows(revenue, fonts, totals);
			document.add(revenue);

			document.add(new Paragraph("Tiền mặt", fonts.subHeading));
			PdfPTable cash = twoColumns(fonts);
			amountRow(cash, fonts, "Đã nộp giữa ca", totals.drops());
			pettyCashRows(cash, fonts, totals, false);
			amountRow(cash, fonts, "Tiền mặt phải nộp (giữa ca + khi kết ca)", dayClose.cashToDeposit());
			cash.addCell(cell("Tổng chênh lệch các ca", fonts.normal));
			cash.addCell(right(varianceText(dayClose.varianceTotal()), fonts.bold));
			document.add(cash);

			document.add(new Paragraph("Đối soát thẻ", fonts.subHeading));
			PdfPTable atm = twoColumns(fonts);
			amountRow(atm, fonts, "Thu ATM theo hệ thống", totals.atmIn());
			amountRow(atm, fonts, "Theo phiếu chốt máy POS ngân hàng", dayClose.atmSettlement());
			atm.addCell(cell("Chênh lệch", fonts.normal));
			atm.addCell(right(varianceText(dayClose.atmDifference()), fonts.bold));
			document.add(atm);

			document.add(new Paragraph("Các ca trong ngày", fonts.subHeading));
			PdfPTable sessions = new PdfPTable(new float[] { 2.4f, 1.6f, 3, 2, 2 });
			sessions.setWidthPercentage(100);
			sessions.setSpacingBefore(4);
			sessions.setSpacingAfter(8);
			for (String header : new String[] { "Ca", "Quầy", "Thu ngân", "Tiền đếm", "Chênh lệch" }) {
				sessions.addCell(cell(header, fonts.bold));
			}
			for (CashSessionSummaryDto session : dayClose.sessions()) {
				sessions.addCell(cell(session.sessionId(), fonts.normal));
				sessions.addCell(cell(text(session.registerName()), fonts.normal));
				sessions.addCell(cell(text(session.openedByName()), fonts.normal));
				sessions.addCell(right(session.counted() == null ? "" : Money.vnd(session.counted()), fonts.normal));
				sessions.addCell(right(session.variance() == null ? "" : varianceText(session.variance()), fonts.normal));
			}
			document.add(sessions);

			note(document, fonts, "Ghi chú", dayClose.note());
			signatures(document, fonts, "Người lập", "Kế toán", "Cửa hàng trưởng");
		} finally {
			document.close();
		}
	}

	// ---------------------------------------------------------------- bố cục

	private static final class Fonts {
		final Font heading;
		final Font subHeading;
		final Font bold;
		final Font normal;
		final Font italic;

		Fonts() throws IOException, DocumentException {
			BaseFont bf = PdfFonts.unicode();
			heading = new Font(bf, 20, Font.BOLD);
			subHeading = new Font(bf, 14, Font.BOLD);
			bold = new Font(bf, 12, Font.BOLD);
			normal = new Font(bf, 12);
			italic = new Font(bf, 11, Font.ITALIC);
		}

		LineSeparator separator() {
			return PdfFonts.separator(normal);
		}
	}

	private static Document open(OutputStream out) throws DocumentException {
		Document document = new Document();
		document.setMargins(28, 28, 32, 24);
		PdfWriter writer = PdfWriter.getInstance(document, out);
		PdfFonts.vietnamese(writer);
		document.open();
		return document;
	}

	private static void title(Document document, Fonts fonts, Letterhead company, String title, String id)
			throws DocumentException {
		document.add(centered(new Paragraph(company.heading(), fonts.heading)));
		document.add(centered(new Paragraph(title, fonts.subHeading)));
		document.add(centered(new Paragraph("Số: " + id, fonts.italic)));
		document.add(fonts.separator());
	}

	private static PdfPTable countTable(Fonts fonts, List<CashCountLine> counts) throws DocumentException {
		PdfPTable table = new PdfPTable(new float[] { 2, 1, 2 });
		table.setWidthPercentage(70);
		table.setHorizontalAlignment(Element.ALIGN_LEFT);
		table.setSpacingBefore(4);
		table.setSpacingAfter(6);
		for (String header : new String[] { "Mệnh giá", "Số tờ", "Thành tiền" }) {
			table.addCell(cell(header, fonts.bold));
		}
		for (CashCountLine line : counts) {
			table.addCell(right(Money.vnd(line.denomination()), fonts.normal));
			table.addCell(right(Integer.toString(line.quantity()), fonts.normal));
			table.addCell(right(Money.vnd(line.amount()), fonts.normal));
		}
		return table;
	}

	private static PdfPTable twoColumns(Fonts fonts) throws DocumentException {
		PdfPTable table = new PdfPTable(new float[] { 5, 2 });
		table.setWidthPercentage(100);
		table.setSpacingBefore(4);
		table.setSpacingAfter(8);
		return table;
	}

	/** Thu qua cổng (PayOS, MoMo): không vào két, đối soát trên màn hình Đối soát thanh toán. Chỉ in khi có. */
	private static void gatewayRows(PdfPTable table, Fonts fonts, CashTotalsDto totals) {
		if (totals.payosSales() != 0) {
			amountRow(table, fonts, "Chuyển khoản PayOS (không vào két)", totals.payosSales());
		}
		if (totals.momoSales() != 0) {
			amountRow(table, fonts, "Ví MoMo (không vào két)", totals.momoSales());
		}
	}

	/**
	 * Phiếu chi, phiếu thu quỹ tiền mặt ngoài bán hàng (V17). Chỉ in khi có.
	 *
	 * @param signed phiếu chi in số âm (dòng cộng trừ ra tiền phải có của phiếu kết ca)
	 */
	private static void pettyCashRows(PdfPTable table, Fonts fonts, CashTotalsDto totals, boolean signed) {
		if (totals.pettyCashOut() != 0) {
			amountRow(table, fonts, "Phiếu chi (ngoài bán hàng)", signed ? -totals.pettyCashOut() : totals.pettyCashOut());
		}
		if (totals.pettyCashIn() != 0) {
			amountRow(table, fonts, "Phiếu thu (ngoài bán hàng)", totals.pettyCashIn());
		}
	}

	private static void amountRow(PdfPTable table, Fonts fonts, String label, Double amount) {
		table.addCell(cell(label, fonts.normal));
		table.addCell(right(amount == null ? "" : Money.vnd(amount), fonts.normal));
	}

	private static void note(Document document, Fonts fonts, String label, String text) throws DocumentException {
		if (text != null && !text.isBlank()) {
			document.add(new Paragraph(label + ":  " + text, fonts.normal));
		}
	}

	private static void signatures(Document document, Fonts fonts, String... roles) throws DocumentException {
		PdfPTable table = new PdfPTable(roles.length);
		table.setWidthPercentage(100);
		table.setSpacingBefore(18);
		for (String role : roles) {
			PdfPCell cell = new PdfPCell();
			cell.setBorder(PdfPCell.NO_BORDER);
			Paragraph title = centered(new Paragraph(role, fonts.bold));
			cell.addElement(title);
			cell.addElement(centered(new Paragraph("(Kí, ghi rõ họ tên)", fonts.italic)));
			cell.setMinimumHeight(80);
			table.addCell(cell);
		}
		document.add(table);
	}

	private static String varianceText(double variance) {
		if (Math.abs(variance) < 0.5) {
			return "Khớp";
		}
		return (variance > 0 ? "Thừa " : "Thiếu ") + Money.vnd(Math.abs(variance));
	}

	private static PdfPCell cell(String text, Font font) {
		PdfPCell cell = new PdfPCell(new Phrase(text, font));
		cell.setPadding(4);
		return cell;
	}

	private static PdfPCell right(String text, Font font) {
		PdfPCell cell = cell(text, font);
		cell.setHorizontalAlignment(Element.ALIGN_RIGHT);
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
