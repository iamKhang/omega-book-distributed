package com.omegabook.server.cash;

import java.util.List;

import com.omegabook.common.dto.cash.CashCountLine;
import com.omegabook.common.dto.cash.CashDropDto;
import com.omegabook.common.dto.cash.CashSessionDto;
import com.omegabook.common.dto.cash.CashSessionSummaryDto;
import com.omegabook.common.dto.cash.CashTotalsDto;
import com.omegabook.common.dto.cash.DayCloseDto;
import com.omegabook.common.dto.cash.RegisterDto;
import com.omegabook.server.domain.CashCount;
import com.omegabook.server.domain.CashDrop;
import com.omegabook.server.domain.CashSession;
import com.omegabook.server.domain.DayClose;
import com.omegabook.server.domain.Employee;
import com.omegabook.server.domain.Register;
import com.omegabook.server.domain.SessionCount;

final class CashMapper {

	private CashMapper() {
	}

	static RegisterDto toDto(Register register, CashSession open) {
		return new RegisterDto(register.getRegisterId(), register.getStore().getStoreId(),
				register.getStore().getName(), register.getName(), register.isActive(),
				open == null ? null : open.getSessionId(), open == null ? null : open.getOpenedBy().getEmployeeId(),
				open == null ? null : open.getOpenedBy().getName(), open == null ? null : open.getOpenedAt());
	}

	static CashSessionSummaryDto toSummary(CashSession session) {
		return new CashSessionSummaryDto(session.getSessionId(), session.getStore().getStoreId(),
				session.getStore().getName(), session.getRegister().getRegisterId(), session.getRegister().getName(),
				session.getStatus(), session.getBusinessDate(), session.getOpenedAt(), name(session.getOpenedBy()),
				session.getClosedAt(), name(session.getClosedBy()), session.getCountedCash(), session.getVariance(),
				session.isNeedsReview(), session.isReviewed(), session.isExplained());
	}

	/**
	 * @param blind ẩn số hệ thống (tiền đầu ca theo sổ, tiền thu theo phương thức) với thu ngân đang giữ ca
	 */
	static CashSessionDto toDto(CashSession session, CashTotalsDto totals, List<CashDrop> drops, boolean blind) {
		return new CashSessionDto(session.getSessionId(), session.getStore().getStoreId(),
				session.getStore().getName(), session.getRegister().getRegisterId(), session.getRegister().getName(),
				session.getStatus(), session.getBusinessDate(), blind, session.getOpenedAt(),
				id(session.getOpenedBy()), name(session.getOpenedBy()), session.getOpeningCounted(),
				blind ? null : session.getOpeningExpected(), session.getOpeningNote(), session.getClosedAt(),
				id(session.getClosedBy()), name(session.getClosedBy()), id(session.getWitness()),
				name(session.getWitness()), session.isClosedOnBehalf(), session.getExpectedCash(),
				session.getCountedCash(), session.getVariance(), session.getKeptFloat(), session.getHandedOver(),
				session.getClosingNote(), session.getExplanation(), session.isNeedsReview(),
				name(session.getReviewedBy()), session.getReviewedAt(), session.getReviewNote(),
				blind ? null : totals, lines(session.countsOf(SessionCount.OPENING)),
				lines(session.countsOf(SessionCount.CLOSING)), drops.stream().map(CashMapper::toDto).toList());
	}

	static CashDropDto toDto(CashDrop drop) {
		return new CashDropDto(drop.getDropId(), drop.getCreatedAt(), id(drop.getCreatedBy()),
				name(drop.getCreatedBy()), id(drop.getApprovedBy()), name(drop.getApprovedBy()), drop.getAmount(),
				drop.getNote(), lines(drop.getCounts()));
	}

	static DayCloseDto toDto(DayClose dayClose, List<CashSessionSummaryDto> sessions) {
		CashTotalsDto totals = dayClose.totals();
		return new DayCloseDto(dayClose.getDayCloseId(), dayClose.getStore().getStoreId(),
				dayClose.getStore().getName(), dayClose.getBusinessDate(), dayClose.getCreatedAt(),
				id(dayClose.getCreatedBy()), name(dayClose.getCreatedBy()), totals, dayClose.getVarianceTotal(),
				dayClose.getCashToDeposit(), dayClose.getAtmSettlement(), dayClose.getAtmSettlement() - totals.atmIn(),
				dayClose.getNote(), sessions);
	}

	static List<CashCountLine> lines(List<CashCount> counts) {
		return counts.stream().sorted((a, b) -> Integer.compare(b.getDenomination(), a.getDenomination()))
				.map(CashCount::toLine).toList();
	}

	private static String id(Employee employee) {
		return employee == null ? null : employee.getEmployeeId();
	}

	private static String name(Employee employee) {
		return employee == null ? null : employee.getName();
	}
}
