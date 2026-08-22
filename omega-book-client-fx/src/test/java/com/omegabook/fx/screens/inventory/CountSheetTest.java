package com.omegabook.fx.screens.inventory;

import static com.omegabook.fx.screens.inventory.StockData.count;
import static com.omegabook.fx.screens.inventory.StockData.stocktake;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.omegabook.common.dto.inventory.CountLine;
import com.omegabook.common.enums.StocktakeStatus;

/** Bảng đếm kiểm kê: đếm nhanh, dòng chưa lưu, yêu cầu gửi server, điều kiện cân bằng, tách mã sản phẩm. */
class CountSheetTest {

	@Test
	void incrementCountsScannedProductAndMarksDirty() {
		CountSheet sheet = new CountSheet(stocktake("KK01", StocktakeStatus.OPEN, StockData.HOME,
				List.of(count("SP01", 5, null, null), count("SP02", 3, 3, null))));
		assertEquals(0, sheet.dirtyCount());
		assertEquals(1, sheet.increment("sp01").counted());
		assertEquals(2, sheet.increment(" SP01 ").counted());
		assertEquals(4, sheet.increment("SP02").counted());
		assertNull(sheet.increment("SP99"));
		assertEquals(2, sheet.dirtyCount());
		assertEquals("Đã đếm 1/2 sản phẩm · 2 dòng chưa lưu", sheet.summary());
	}

	@Test
	void requestHoldsOnlyChangedRowsAndNullClearsCount() {
		CountSheet sheet = new CountSheet(stocktake("KK01", StocktakeStatus.OPEN, StockData.HOME,
				List.of(count("SP01", 5, 4, "Mất"), count("SP02", 3, 3, null), count("SP03", 2, null, null))));
		sheet.find("SP01").counted(null);
		sheet.find("SP03").counted(2);
		sheet.find("SP03").reason("  ");
		List<CountLine> lines = sheet.request().lines();
		assertEquals(2, lines.size());
		assertEquals(new CountLine("SP01", null, "Mất"), lines.get(0));
		assertEquals(new CountLine("SP03", 2, null), lines.get(1));
	}

	@Test
	void negativeCountIsRejected() {
		CountSheet sheet = new CountSheet(stocktake("KK01", StocktakeStatus.OPEN, StockData.HOME,
				List.of(count("SP01", 5, null, null))));
		assertNull(sheet.validate());
		sheet.find("SP01").counted(-1);
		assertEquals("Số đếm của SP01 không được âm", sheet.validate());
	}

	@Test
	void replaceResetsDirtyRows() {
		CountSheet sheet = new CountSheet(stocktake("KK01", StocktakeStatus.OPEN, StockData.HOME,
				List.of(count("SP01", 5, null, null))));
		sheet.increment("SP01");
		sheet.replace(stocktake("KK01", StocktakeStatus.OPEN, StockData.HOME, List.of(count("SP01", 5, 1, null))));
		assertEquals(0, sheet.dirtyCount());
		assertEquals(1, sheet.find("SP01").counted());
		assertFalse(sheet.find("SP01").dirty());
	}

	@Test
	void balanceNeedsReasonsForDifferencesAndAtLeastOneCount() {
		assertEquals("Chưa nhập số đếm cho sản phẩm nào", CountSheet.balanceProblem(stocktake("KK01",
				StocktakeStatus.OPEN, StockData.HOME, List.of(count("SP01", 5, null, null)))));
		assertEquals("Các sản phẩm bị lệch cần ghi nguyên nhân trước khi cân bằng: SP02",
				CountSheet.balanceProblem(stocktake("KK01", StocktakeStatus.OPEN, StockData.HOME,
						List.of(count("SP01", 5, 5, null), count("SP02", 5, 3, " "), count("SP03", 1, 2, "Nhập nhầm")))));
		assertNull(CountSheet.balanceProblem(stocktake("KK01", StocktakeStatus.OPEN, StockData.HOME,
				List.of(count("SP01", 5, 5, null), count("SP02", 5, 3, "Mất")))));
		String message = CountSheet.balanceMessage(stocktake("KK01", StocktakeStatus.OPEN, StockData.HOME,
				List.of(count("SP01", 5, 6, "Thừa"), count("SP02", 5, 3, "Mất"), count("SP03", 1, null, null))));
		assertTrue(message.startsWith("Đã đếm 2/3 sản phẩm (sản phẩm chưa đếm giữ nguyên tồn).\nThừa 1 ("), message);
		assertTrue(message.contains("thiếu 2 ("), message);
	}

	@Test
	void moreThanTenMissingReasonsAreCut() {
		List<com.omegabook.common.dto.inventory.StocktakeLineDto> lines = new java.util.ArrayList<>();
		for (int i = 1; i <= 12; i++) {
			lines.add(count("SP" + i, 5, 4, null));
		}
		String problem = CountSheet.balanceProblem(stocktake("KK01", StocktakeStatus.OPEN, StockData.HOME, lines));
		assertTrue(problem.endsWith("SP10..."), problem);
		assertFalse(problem.contains("SP11"));
	}

	@Test
	void parseIdsSplitsOnCommasSemicolonsAndWhitespace() {
		assertEquals(List.of("SP01", "SP02", "SP03"), CountSheet.parseIds(" SP01, SP02;SP03\nSP01  "));
		assertEquals(List.of(), CountSheet.parseIds("  ,; \n"));
		assertEquals(List.of(), CountSheet.parseIds(null));
	}
}
