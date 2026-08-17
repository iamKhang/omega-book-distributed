package com.omegabook.client.export;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.time.LocalDateTime;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.omegabook.client.print.VoucherFixtures;
import com.omegabook.common.dto.voucher.VoucherExportDto;
import com.omegabook.common.enums.VoucherCodeStatus;

class VoucherExcelTest {

	@Test
	void oneRowPerCodeWithStatusAndSource() {
		VoucherExportDto export = new VoucherExportDto(
				VoucherFixtures.detail(VoucherFixtures.percentBatch(), List.of()),
				List.of(VoucherFixtures.code(1, "TET26-K7QM-8XPA-R", VoucherCodeStatus.NEW, false),
						VoucherFixtures.code(2, "TET26-M3NP-Q2WE-5", VoucherCodeStatus.ISSUED, false)),
				LocalDateTime.of(2026, 12, 15, 10, 0));

		ExcelTable table = VoucherExcel.table(export);

		assertEquals("Mã voucher đợt VC151220260001 - Tết 2026", table.title());
		assertEquals(15, table.columns().size());
		assertEquals(2, table.rows().size());
		assertEquals(List.of(1, "TET26-K7QM-8XPA-R", "Chưa phát hành", "Sinh tự động"),
				table.rows().get(0).subList(0, 4));
		assertEquals("Đã phát hành", table.rows().get(1).get(2));
		assertEquals("Voucher_VC1.xlsx", VoucherExcel.fileName("VC1"));
	}
}
