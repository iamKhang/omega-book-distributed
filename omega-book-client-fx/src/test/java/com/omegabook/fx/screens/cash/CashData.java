package com.omegabook.fx.screens.cash;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import com.omegabook.common.dto.cash.CashCountLine;
import com.omegabook.common.dto.cash.CashDropDto;
import com.omegabook.common.dto.cash.CashSessionDto;
import com.omegabook.common.dto.cash.CashSessionSummaryDto;
import com.omegabook.common.dto.cash.CashTotalsDto;
import com.omegabook.common.dto.cash.DayCloseDto;
import com.omegabook.common.dto.cash.DayClosePreviewDto;
import com.omegabook.common.enums.CashSessionStatus;

/** Dữ liệu mẫu cho test quỹ tiền mặt (người mở ca NV0001 là người đang đăng nhập trong máy chủ giả). */
final class CashData {

	static final LocalDate DAY = LocalDate.of(2026, 12, 14);
	static final LocalDateTime OPENED = LocalDateTime.of(2026, 12, 14, 8, 0);
	static final CashTotalsDto TOTALS = new CashTotalsDto(5, 1000000, 200000, 0, 100000, 0);

	private CashData() {
	}

	static CashSessionDto session(String id, CashSessionStatus status, Double variance, String explanation,
			boolean needsReview, String reviewedBy) {
		return session(id, status, variance, explanation, needsReview, reviewedBy, "NV0001", "Nguyễn Văn An");
	}

	static CashSessionDto session(String id, CashSessionStatus status, Double variance, String explanation,
			boolean needsReview, String reviewedBy, String openerId, String openerName) {
		boolean closed = status == CashSessionStatus.CLOSED;
		return new CashSessionDto(id, "CH01", "Omega Quận 1", "Q01", "Quầy 1", status, DAY, true, OPENED, openerId,
				openerName, 1500000, 1765000.0, null, closed ? OPENED.plusHours(8) : null,
				closed ? openerId : null, closed ? openerName : null, closed ? "NV0003" : null,
				closed ? "Lê Văn Cường" : null, false, closed ? 2500000.0 : null,
				closed ? 2500000.0 + (variance == null ? 0 : variance) : null, closed ? variance : null,
				closed ? 1500000.0 : null, closed ? 1000000.0 + (variance == null ? 0 : variance) : null, null,
				explanation, needsReview, reviewedBy, reviewedBy == null ? null : OPENED.plusHours(9),
				reviewedBy == null ? null : "Đã nhắc nhở", TOTALS,
				List.of(new CashCountLine(500000, 3)),
				closed ? List.of(new CashCountLine(500000, 5)) : List.of(),
				List.of(new CashDropDto("NT01", OPENED.plusHours(3), "NV0001", "Nguyễn Văn An", "NV0002",
						"Trần Thị Bình", 500000, null, List.of(new CashCountLine(500000, 1)))));
	}

	static CashSessionSummaryDto summary(CashSessionDto s) {
		return new CashSessionSummaryDto(s.sessionId(), s.storeId(), s.storeName(), s.registerId(), s.registerName(),
				s.status(), s.businessDate(), s.openedAt(), s.openedByName(), s.closedAt(), s.closedByName(),
				s.counted(), s.variance(), s.needsReview(), s.reviewedByName() != null, s.explanation() != null);
	}

	static DayClosePreviewDto preview(List<String> blockers, String dayCloseId) {
		return preview(DAY, blockers, dayCloseId);
	}

	static DayClosePreviewDto preview(LocalDate date, List<String> blockers, String dayCloseId) {
		return new DayClosePreviewDto("CH01", "Omega Quận 1", date, TOTALS, -20000, 980000,
				List.of(summary(session("CA02", CashSessionStatus.CLOSED, -20000.0, "Thối nhầm", false, null))),
				blockers, dayCloseId);
	}

	static DayCloseDto dayClose(String id, double atmSettlement) {
		return new DayCloseDto(id, "CH01", "Omega Quận 1", DAY, OPENED.plusHours(10), "NV0002", "Trần Thị Bình",
				TOTALS, -20000, 980000, atmSettlement, atmSettlement - TOTALS.atmIn(), null,
				List.of(summary(session("CA02", CashSessionStatus.CLOSED, -20000.0, "Thối nhầm", false, null))));
	}
}
