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
	}

	@Test
	void writesDayCloseSlip() throws Exception {
		DayCloseDto dayClose = dayClose();

		ByteArrayOutputStream out = new ByteArrayOutputStream();
		CashPdf.write(dayClose, Letterhead.DEFAULT, out);

		assertEquals("%PDF", new String(out.toByteArray(), 0, 4, StandardCharsets.US_ASCII));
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
