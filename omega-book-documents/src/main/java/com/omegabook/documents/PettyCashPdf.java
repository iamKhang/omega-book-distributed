package com.omegabook.documents;

import java.io.IOException;
import java.io.OutputStream;
import java.time.format.DateTimeFormatter;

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

import com.omegabook.common.dto.pettycash.PettyCashDto;
import com.omegabook.common.enums.PettyCashKind;
import com.omegabook.common.enums.PettyCashStatus;

/**
 * Phiếu thu / phiếu chi quỹ tiền mặt (bố cục gần mẫu 01-TT / 02-TT: đầu doanh nghiệp, số phiếu, ngày, người nộp /
 * nhận tiền, lí do, số tiền, viết bằng chữ, chứng từ kèm theo, chữ kí người lập, người nộp / nhận, quản lí).
 */
public final class PettyCashPdf {

	private static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

	private PettyCashPdf() {
	}

	/** Tên file: mã phiếu, ví dụ {@code PC251220260001}. */
	public static String fileName(PettyCashDto slip) {
		return slip.pettyCashId();
	}

	public static void write(PettyCashDto slip, Letterhead company, OutputStream out)
			throws IOException, DocumentException {
		BaseFont bf = PdfFonts.unicode();
		Font heading = new Font(bf, 18, Font.BOLD);
		Font title = new Font(bf, 20, Font.BOLD);
		Font bold = new Font(bf, 12, Font.BOLD);
		Font normal = new Font(bf, 12);
		Font italic = new Font(bf, 11, Font.ITALIC);
		boolean cashOut = slip.kind() == PettyCashKind.CASH_OUT;

		Document document = new Document();
		document.setMargins(36, 36, 32, 24);
		PdfWriter writer = PdfWriter.getInstance(document, out);
		PdfFonts.vietnamese(writer);
		document.open();
		try {
			document.add(centered(new Paragraph(company.heading(), heading)));
			if (company.address() != null) {
				document.add(centered(new Paragraph(company.address(), italic)));
			}
			if (company.legalLine() != null) {
				document.add(centered(new Paragraph(company.legalLine(), italic)));
			}
			document.add(PdfFonts.separator(normal));
			Paragraph name = centered(new Paragraph(cashOut ? "PHIẾU CHI" : "PHIẾU THU", title));
			name.setSpacingBefore(6);
			document.add(name);
			document.add(centered(new Paragraph("Số: " + slip.pettyCashId(), italic)));
			document.add(centered(new Paragraph("Ngày " + DATE_TIME.format(slip.createdAt()), italic)));
			if (slip.status() == PettyCashStatus.VOIDED) {
				Paragraph voided = centered(new Paragraph("ĐÃ HUỶ"
						+ (slip.voidedAt() == null ? "" : " lúc " + DATE_TIME.format(slip.voidedAt()))
						+ (slip.voidedByName() == null ? "" : " bởi " + slip.voidedByName())
						+ (slip.voidReason() == null ? "" : ": " + slip.voidReason()), bold));
				voided.setSpacingBefore(4);
				document.add(voided);
			}

			PdfPTable rows = new PdfPTable(new float[] { 2.3f, 5 });
			rows.setWidthPercentage(100);
			rows.setSpacingBefore(12);
			rows.setSpacingAfter(6);
			row(rows, cashOut ? "Họ tên người nhận tiền" : "Họ tên người nộp tiền", text(slip.counterparty()), normal,
					bold);
			row(rows, cashOut ? "Lí do chi" : "Lí do thu", slip.reason(), normal, normal);
			row(rows, "Khoản mục", slip.categoryLabel(), normal, normal);
			row(rows, "Số tiền", Money.vnd(slip.amount()), normal, bold);
			row(rows, "Viết bằng chữ", MoneyWords.vnd(slip.amount()), normal, italic);
			row(rows, "Kèm theo", slip.reference() == null ? "" : slip.reference() + " (chứng từ gốc)", normal,
					normal);
			row(rows, "Cửa hàng, quầy", slip.storeName() + " - " + slip.registerName() + " (ca " + slip.sessionId()
					+ ")", normal, normal);
			row(rows, "Người lập", slip.createdByName() + " lúc " + DATE_TIME.format(slip.createdAt()), normal,
					normal);
			if (slip.approvedByName() != null) {
				row(rows, "Duyệt chi vượt hạn mức", slip.approvedByName()
						+ (slip.approvedAt() == null ? "" : " lúc " + DATE_TIME.format(slip.approvedAt())), normal,
						normal);
			}
			document.add(rows);

			PdfPTable signatures = new PdfPTable(3);
			signatures.setWidthPercentage(100);
			signatures.setSpacingBefore(18);
			for (String role : new String[] { "Người lập phiếu", cashOut ? "Người nhận tiền" : "Người nộp tiền",
					"Quản lí" }) {
				PdfPCell cell = new PdfPCell();
				cell.setBorder(PdfPCell.NO_BORDER);
				cell.addElement(centered(new Paragraph(role, bold)));
				cell.addElement(centered(new Paragraph("(Kí, ghi rõ họ tên)", italic)));
				cell.setMinimumHeight(80);
				signatures.addCell(cell);
			}
			document.add(signatures);
		} finally {
			document.close();
		}
	}

	private static void row(PdfPTable table, String label, String value, Font labelFont, Font valueFont) {
		table.addCell(cell(label + ":", labelFont));
		table.addCell(cell(value, valueFont));
	}

	private static PdfPCell cell(String text, Font font) {
		PdfPCell cell = new PdfPCell(new Phrase(text, font));
		cell.setBorder(PdfPCell.NO_BORDER);
		cell.setPaddingTop(3);
		cell.setPaddingBottom(5);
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
