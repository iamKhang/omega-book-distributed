package com.omegabook.fx.screens.cash;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.omegabook.common.dto.cash.CashCountLine;
import com.omegabook.common.dto.cash.CashSessionSummaryDto;
import com.omegabook.common.dto.cash.CashTotalsDto;
import com.omegabook.common.dto.cash.DayClosePreviewDto;
import com.omegabook.common.enums.CashSessionStatus;
import com.omegabook.fx.ui.Tone;

/** Quy tắc thuần của các màn hình quỹ tiền mặt. */
class CashRulesTest {

	static final LocalDate DAY = LocalDate.of(2026, 12, 14);

	static CashSessionSummaryDto summary(CashSessionStatus status, Double variance, boolean needsReview,
			boolean reviewed, boolean explained) {
		return new CashSessionSummaryDto("CA01", "CH01", "Omega Quận 1", "Q01", "Quầy 1", status, DAY,
				LocalDateTime.of(2026, 12, 14, 8, 0), "Nguyễn Văn An", null, null, variance == null ? null : 1000000.0,
				variance, needsReview, reviewed, explained);
	}

	@Test
	void handlingFollowsTheOldScreen() {
		assertEquals("", CashRules.handling(summary(CashSessionStatus.OPEN, -5000.0, false, false, false)));
		assertEquals("", CashRules.handling(summary(CashSessionStatus.CLOSED, 0.2, false, false, false)));
		assertEquals("Chưa giải trình", CashRules.handling(summary(CashSessionStatus.CLOSED, -5000.0, true, false, false)));
		assertEquals("Chờ quản lý xác nhận",
				CashRules.handling(summary(CashSessionStatus.CLOSED, -5000.0, true, false, true)));
		assertEquals("Quản lý đã xác nhận",
				CashRules.handling(summary(CashSessionStatus.CLOSED, -5000.0, true, true, true)));
		assertEquals("Đã giải trình", CashRules.handling(summary(CashSessionStatus.CLOSED, 2000.0, false, false, true)));
		assertTrue(CashRules.attention(summary(CashSessionStatus.CLOSED, -5000.0, true, false, true)));
		assertFalse(CashRules.attention(summary(CashSessionStatus.CLOSED, -5000.0, true, true, true)));
		assertEquals(Tone.DANGER, CashRules.handlingTone("Chưa giải trình"));
		assertEquals(Tone.NEUTRAL, CashRules.handlingTone(""));
	}

	@Test
	void sessionPermissions() {
		var open = CashData.session("CA01", CashSessionStatus.OPEN, null, null, false, null);
		assertTrue(CashRules.canClose(open, false, "NV0001"));
		assertFalse(CashRules.canClose(open, false, "NV0002"));
		assertTrue(CashRules.canClose(open, true, "NV0002"));
		assertTrue(CashRules.closesOwn(open, "NV0001"));

		var pending = CashData.session("CA02", CashSessionStatus.CLOSED, -50000.0, null, true, null);
		assertTrue(CashRules.canExplain(pending, false, "NV0001"));
		assertFalse(CashRules.canExplain(pending, false, "NV0009"));
		assertTrue(CashRules.canExplain(pending, true, "NV0009"));
		assertFalse(CashRules.canReview(pending, true, "NV0002"));
		assertEquals("Cần ghi lí do chênh lệch trước khi quản lý xác nhận", CashRules.reviewHint(pending, true, "NV0002"));

		var explained = CashData.session("CA03", CashSessionStatus.CLOSED, -50000.0, "Thối nhầm", true, null);
		assertTrue(CashRules.canReview(explained, true, "NV0002"));
		assertFalse(CashRules.canReview(explained, true, "NV0001"));
		assertFalse(CashRules.canReview(explained, false, "NV0002"));
		assertNull(CashRules.reviewHint(explained, true, "NV0002"));
		assertEquals("Người mở ca không tự xác nhận chênh lệch của mình", CashRules.reviewHint(explained, true, "NV0001"));
		var reviewed = CashData.session("CA04", CashSessionStatus.CLOSED, -50000.0, "Thối nhầm", true, "Lê Quản Lý");
		assertFalse(CashRules.pendingReview(reviewed));
		assertFalse(CashRules.canReview(reviewed, true, "NV0002"));
	}

	@Test
	void countsAndOpening() {
		assertEquals("500.000×2, 10.000×3",
				CashRules.counts(List.of(new CashCountLine(500000, 2), new CashCountLine(200000, 0),
						new CashCountLine(10000, 3))));
		assertEquals("", CashRules.counts(List.of()));
		var open = CashData.session("CA01", CashSessionStatus.OPEN, null, null, false, null);
		assertTrue(CashRules.opening(open).contains("(ca trước để lại"), CashRules.opening(open));
	}

	@Test
	void dayCloseChecks() {
		DayClosePreviewDto ready = CashData.preview(List.of(), null);
		DayClosePreviewDto blocked = CashData.preview(List.of("Quầy 1 còn ca CA01 đang mở"), null);
		DayClosePreviewDto closed = CashData.preview(List.of(), "KT0001");
		assertEquals("Vui lòng chờ tải xong số liệu ngày", CashRules.closeError(null, "CH01", DAY));
		assertEquals("Vui lòng chờ tải xong số liệu ngày", CashRules.closeError(ready, "CH01", DAY.minusDays(1)));
		assertEquals("Vui lòng chờ tải xong số liệu ngày", CashRules.closeError(ready, "CH02", DAY));
		assertNull(CashRules.closeError(ready, "CH01", DAY));
		assertEquals("Chưa chốt được ngày này:\n- Quầy 1 còn ca CA01 đang mở", CashRules.closeError(blocked, "CH01", DAY));
		assertEquals("Ngày này đã kết toán: phiếu KT0001", CashRules.closeError(closed, "CH01", DAY));
		assertEquals("Ngày này đã đủ điều kiện kết toán", CashRules.previewMessage(ready));
		assertEquals(Tone.DANGER, CashRules.previewTone(blocked));
		assertEquals(Tone.INFO, CashRules.previewTone(closed));
		assertEquals("Vui lòng nhập tổng tiền theo phiếu chốt máy POS (0 nếu không có)", CashRules.atmError(null));
		assertEquals("Vui lòng nhập tổng tiền theo phiếu chốt máy POS (0 nếu không có)", CashRules.atmError(-1.0));
		assertNull(CashRules.atmError(0.0));
		assertEquals("Khớp so với hệ thống", CashRules.atmDifference(300000.0, ready));
		assertTrue(CashRules.atmDifference(290000.0, ready).startsWith("Thiếu 10.000"),
				CashRules.atmDifference(290000.0, ready));
		assertEquals("", CashRules.atmDifference(null, ready));
		assertEquals(new CashTotalsDto(5, 1000000, 200000, 0, 100000, 0).atmIn(), ready.totals().atmIn());
	}
}
