package com.omegabook.client.print;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.itextpdf.text.pdf.PdfReader;
import com.itextpdf.text.pdf.parser.PdfTextExtractor;
import com.omegabook.common.dto.admin.CompanyInfoDto;
import com.omegabook.common.dto.sales.BillDto;

/** Thông tin doanh nghiệp (màn hình Quản trị hệ thống) in trên hoá đơn, phiếu thay cho chữ ghi cứng. */
class LetterheadPrintTest {

	private static final Letterhead COMPANY = new Letterhead(new CompanyInfoDto("Nhà sách Ánh Dương",
			"Đọc mỗi ngày", "0312345678", "1 Lê Lợi, Quận 1", "1900 1234", "anhduong.vn", "Hẹn gặp lại bạn!"));

	private static String text(byte[] pdf) throws Exception {
		PdfReader reader = new PdfReader(pdf);
		try {
			StringBuilder sb = new StringBuilder();
			for (int page = 1; page <= reader.getNumberOfPages(); page++) {
				sb.append(PdfTextExtractor.getTextFromPage(reader, page)).append('\n');
			}
			return sb.toString();
		} finally {
			reader.close();
		}
	}

	private static void has(Object actual, String... parts) {
		String text = String.valueOf(actual);
		for (String part : parts) {
			assertTrue(text.contains(part), () -> "Thiếu \"" + part + "\" trong:\n" + text);
		}
	}

	private static void lacks(String text, String... parts) {
		for (String part : parts) {
			assertFalse(text.contains(part), () -> "Không được có \"" + part + "\" trong:\n" + text);
		}
	}

	private static void starts(String text, String prefix) {
		assertTrue(text.startsWith(prefix), text);
	}

	@Test
	void billPrintsCompanyAndSellingStore() throws Exception {
		BillDto base = BillPdfWriterTest.bill(null, 0);
		BillDto bill = new BillDto(base.orderId(), base.orderAt(), base.employeeId(), base.employeeName(),
				"Ánh Dương Thủ Đức", "5 Võ Văn Ngân, Thủ Đức", base.customer(), base.lines(), base.subTotal(),
				base.promotion(), base.orderDiscount(), base.totalDue(), base.paymentMethod(), base.moneyGiven(),
				base.change(), base.pointsEarned(), base.voucherCode(), base.voucherDiscount(), "02838001122");
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		BillPdfWriter.write(bill, COMPANY, out);

		String text = text(out.toByteArray());
		has(text, "NHÀ SÁCH ÁNH DƯƠNG", "\"Đọc mỗi ngày\"", "MST: 0312345678", "anhduong.vn",
				"Ánh Dương Thủ Đức", "5 Võ Văn Ngân, Thủ Đức", "Điện thoại: 02838001122",
				"Tổng đài góp ý/khiếu nại: 1900 1234", "Nhà sách Ánh Dương chỉ xuất", "Hẹn gặp lại bạn!");
		lacks(text, "OMEGA BOOK", "Vitamin", "1800 0000", "OmegaBook chỉ xuất");
	}

	@Test
	void billWithoutStoreAddressFallsBackToHeadOffice() throws Exception {
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		BillPdfWriter.write(BillPdfWriterTest.bill(null, 0), COMPANY, out);
		has(text(out.toByteArray()), "1 Lê Lợi, Quận 1");

		ByteArrayOutputStream plain = new ByteArrayOutputStream();
		BillPdfWriter.write(BillPdfWriterTest.bill(null, 0), new Letterhead(new CompanyInfoDto("Omega Book", null,
				null, null, null, null, null)), plain);
		has(text(plain.toByteArray()), "OMEGA BOOK");
		lacks(text(plain.toByteArray()), "Tổng đài", "MST", "Hẹn gặp lại");
	}

	@Test
	void defaultsMatchWhatEarlierVersionsPrinted() throws Exception {
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		BillPdfWriter.write(BillPdfWriterTest.bill(null, 0), new Letterhead(null), out);
		has(text(out.toByteArray()), "OMEGA BOOK", "\"Hãy xem sách như là một loại Vitamin\"",
				"12 Nguyễn Văn Bảo, Phường 4, Gò Vấp, Hồ Chí Minh", "Tổng đài góp ý/khiếu nại: 1800 0000",
				"Cảm ơn quý khách. Hẹn gặp lại");
	}

	@Test
	void returnAndCashSlipsUseTheCompanyName() throws Exception {
		ByteArrayOutputStream slip = new ByteArrayOutputStream();
		ReturnPdfWriter.write(ReturnPdfWriterTest.approvedExchange(), COMPANY, slip);
		has(text(slip.toByteArray()), "NHÀ SÁCH ÁNH DƯƠNG", "1900 1234");
		lacks(text(slip.toByteArray()), "OMEGA BOOK", "OmegaBook");

		ByteArrayOutputStream session = new ByteArrayOutputStream();
		CashPdfWriter.write(CashPdfWriterTest.session(), COMPANY, session);
		has(text(session.toByteArray()), "NHÀ SÁCH ÁNH DƯƠNG");
		lacks(text(session.toByteArray()), "OMEGA BOOK");

		ByteArrayOutputStream dayClose = new ByteArrayOutputStream();
		CashPdfWriter.write(CashPdfWriterTest.dayClose(), COMPANY, dayClose);
		has(text(dayClose.toByteArray()), "NHÀ SÁCH ÁNH DƯƠNG");
		lacks(text(dayClose.toByteArray()), "OMEGA BOOK");
	}

	@Test
	void voucherSheetsUseTheCompanyName() throws Exception {
		var batch = VoucherFixtures.detail(VoucherFixtures.amountBatch(), null);
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		VoucherSheetWriter.write(batch, List.of(VoucherFixtures.code(1, "TET26-K7QM-8XPA-R",
				com.omegabook.common.enums.VoucherCodeStatus.ISSUED, false)), COMPANY, out);
		has(text(out.toByteArray()), "NHÀ SÁCH ÁNH DƯƠNG - VOUCHER");
		lacks(text(out.toByteArray()), "OMEGA BOOK");
		has(VoucherSheetWriter.terms(allStores(batch), COMPANY), "Áp dụng tại: mọi cửa hàng Nhà sách Ánh Dương");
	}

	/** Bản sao của đợt với "áp dụng mọi cửa hàng" (không viết lại hết các trường của record). */
	private static com.omegabook.common.dto.voucher.VoucherBatchDetailDto allStores(
			com.omegabook.common.dto.voucher.VoucherBatchDetailDto batch) throws Exception {
		var components = batch.getClass().getRecordComponents();
		Object[] values = new Object[components.length];
		Class<?>[] types = new Class<?>[components.length];
		for (int i = 0; i < components.length; i++) {
			types[i] = components[i].getType();
			values[i] = components[i].getName().equals("allStores") ? Boolean.TRUE
					: components[i].getAccessor().invoke(batch);
		}
		return batch.getClass().getDeclaredConstructor(types).newInstance(values);
	}

	@Test
	void refundNoteNoLongerHardCodesTheRefundDays() {
		var order = ReturnPdfWriterTest.approvedExchange();
		starts(ReturnPdfWriter.refundNote(order, "Nhà sách Ánh Dương"), "Nhà sách Ánh Dương sẽ chuyển");
	}
}
