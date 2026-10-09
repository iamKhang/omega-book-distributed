package com.omegabook.documents;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.omegabook.common.dto.cash.CashCountLine;
import com.omegabook.common.dto.cash.CashDropDto;
import com.omegabook.common.dto.cash.CashSessionDto;
import com.omegabook.common.dto.cash.CashSessionSummaryDto;
import com.omegabook.common.dto.cash.CashTotalsDto;
import com.omegabook.common.dto.cash.DayCloseDto;
import com.omegabook.common.enums.CashSessionStatus;

class CashPdfTest {

	private static final LocalDateTime OPENED = LocalDateTime.of(2026, 12, 14, 7, 30);
	private static final LocalDateTime CLOSED = LocalDateTime.of(2026, 12, 14, 15, 5);

	@Test
	void writesClosedSessionSlipWithDropsAndVariance() throws Exception {
		CashSessionDto session = session();

		ByteArrayOutputStream out = new ByteArrayOutputStream();
		CashPdf.write(session, Letterhead.DEFAULT, out);

		assertEquals("%PDF", new String(out.toByteArray(), 0, 4, StandardCharsets.US_ASCII));
		PdfContent.of(out.toByteArray()).isVietnameseA4().has("OMEGA BOOK", "PHIẾU KẾT CA THU NGÂN",
				"Số: CA141220260000", "Cửa hàng: Omega Gò Vấp Quầy: Quầy 1", "Ngày làm việc: 14/12/2026",
				"Mở ca: Trần Thị Bán lúc 14/12/2026 07:30, tiền đầu ca 1.765.000 ₫",
				"Kết ca: Lê Hoàng Khang lúc 14/12/2026 15:05 (kết hộ)", "Người đồng kiểm: Nguyễn Văn Kiểm",
				"Số theo hệ thống", "Tiền mặt bán hàng (12 hoá đơn)", "2.400.000 ₫", "Tiền phải có", "3.215.000 ₫",
				"Thu qua ATM (đối soát máy POS)", "900.000 ₫", "Số kiểm kê theo mệnh giá", "Mệnh giá", "Số tờ",
				"3.000.000 ₫", "Tiền đếm thực tế", "3.200.000 ₫", "Thiếu 15.000 ₫", "Để lại trong két cho ca sau",
				"Tiền nộp khi kết ca", "1.435.000 ₫", "Nộp tiền giữa ca", "NT141220260000", "-1.000.000 ₫",
				"Ghi chú kết ca: Đếm hai lần", "Lí do chênh lệch: Thối nhầm cho khách",
				"Quản lý xác nhận (Lê Hoàng Khang): Nhắc nhở thu ngân", "Thu ngân", "Quản lý",
				"(Kí, ghi rõ họ tên)").lacks("PayOS", "MoMo");
	}

	@Test
	void writesDayCloseSlip() throws Exception {
		DayCloseDto dayClose = dayClose();

		ByteArrayOutputStream out = new ByteArrayOutputStream();
		CashPdf.write(dayClose, Letterhead.DEFAULT, out);

		assertEquals("%PDF", new String(out.toByteArray(), 0, 4, StandardCharsets.US_ASCII));
		PdfContent.of(out.toByteArray()).isVietnameseA4().has("PHIẾU KẾT TOÁN NGÀY", "Số: KTN141220260000",
				"Người lập: Lê Hoàng Khang lúc 14/12/2026 16:05", "Doanh thu theo phương thức",
				"Tiền mặt bán hàng (20 hoá đơn)", "3.000.000 ₫", "ATM bán hàng", "1.200.000 ₫",
				"ATM khách trả thêm khi đổi hàng", "100.000 ₫", "Tiền mặt phải nộp (giữa ca + khi kết ca)",
				"2.435.000 ₫", "Tổng chênh lệch các ca", "Thiếu 15.000 ₫", "Đối soát thẻ",
				"Theo phiếu chốt máy POS ngân hàng", "1.300.000 ₫", "Khớp", "Các ca trong ngày", "CA141220260000",
				"Trần Thị Bán", "Kế toán", "Cửa hàng trưởng");
	}

	static CashSessionDto session() {
		CashTotalsDto totals = new CashTotalsDto(12, 2_400_000, 900_000, 50_000, 0, 1_000_000);
		return new CashSessionDto("CA141220260000", "ST001", "Omega Gò Vấp", "ST001-Q1", "Quầy 1",
				CashSessionStatus.CLOSED, LocalDate.of(2026, 12, 14), false, OPENED, "NV1", "Trần Thị Bán",
				1_765_000, 1_765_000.0, null, CLOSED, "NV2", "Lê Hoàng Khang", "NV3", "Nguyễn Văn Kiểm", true,
				3_215_000.0, 3_200_000.0, -15_000.0, 1_765_000.0, 1_435_000.0, "Đếm hai lần", "Thối nhầm cho khách",
				true, "Lê Hoàng Khang", CLOSED.plusMinutes(10), "Nhắc nhở thu ngân", totals,
				List.of(new CashCountLine(500_000, 3), new CashCountLine(200_000, 1)),
				List.of(new CashCountLine(500_000, 6), new CashCountLine(100_000, 2)),
				List.of(new CashDropDto("NT141220260000", OPENED.plusHours(4), "NV1", "Trần Thị Bán", "NV2",
						"Lê Hoàng Khang", 1_000_000, null, List.of(new CashCountLine(500_000, 2)))));
	}

	static DayCloseDto dayClose() {
		CashTotalsDto totals = new CashTotalsDto(20, 3_000_000, 1_200_000, 0, 100_000, 1_000_000);
		return new DayCloseDto("KTN141220260000", "ST001", "Omega Gò Vấp", LocalDate.of(2026, 12, 14),
				CLOSED.plusHours(1), "NV2", "Lê Hoàng Khang", totals, -15_000, 2_435_000, 1_300_000, 0, null,
				List.of(new CashSessionSummaryDto("CA141220260000", "ST001", "Omega Gò Vấp", "ST001-Q1", "Quầy 1",
						CashSessionStatus.CLOSED, LocalDate.of(2026, 12, 14), OPENED, "Trần Thị Bán", CLOSED,
						"Lê Hoàng Khang", 3_200_000.0, -15_000.0, true, true, true)));
	}
}
