package com.omegabook.server.cash;

import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Component;

import com.omegabook.common.dto.cash.CashTotalsDto;
import com.omegabook.common.enums.PaymentMethod;
import com.omegabook.common.enums.PettyCashKind;
import com.omegabook.common.enums.PettyCashStatus;
import com.omegabook.common.enums.ReturnStatus;

import jakarta.persistence.EntityManager;

/**
 * Tiền thu theo phương thức của các ca: hoá đơn (tiền mặt, ATM, PayOS, MoMo), tiền khách trả thêm khi đổi hàng, tiền
 * nộp giữa ca, phiếu chi và phiếu thu quỹ tiền mặt.
 */
@Component
public class CashTotals {

	private final EntityManager entityManager;

	public CashTotals(EntityManager entityManager) {
		this.entityManager = entityManager;
	}

	public CashTotalsDto of(String sessionId) {
		return of(List.of(sessionId)).getOrDefault(sessionId, CashTotalsDto.ZERO);
	}

	/** Theo từng ca; ca chưa có giao dịch nào không có trong kết quả. */
	public Map<String, CashTotalsDto> of(Collection<String> sessionIds) {
		Map<String, CashTotalsDto> result = new HashMap<>();
		if (sessionIds.isEmpty()) {
			return result;
		}
		List<Object[]> bills = entityManager.createQuery("""
				select b.cashSession.sessionId, count(b),
				       sum(case when b.paymentMethod = :cash then b.totalDue else 0.0 end),
				       sum(case when b.paymentMethod = :atm then b.totalDue else 0.0 end),
				       sum(case when b.paymentMethod = :payos then b.totalDue else 0.0 end),
				       sum(case when b.paymentMethod = :momo then b.totalDue else 0.0 end)
				from Bill b
				where b.paid = true and b.cashSession.sessionId in :ids
				group by b.cashSession.sessionId
				""", Object[].class).setParameter("ids", sessionIds).setParameter("cash", PaymentMethod.CASH)
				.setParameter("atm", PaymentMethod.ATM).setParameter("payos", PaymentMethod.PAYOS)
				.setParameter("momo", PaymentMethod.MOMO).getResultList();
		for (Object[] row : bills) {
			// Tiền qua cổng (PayOS, MoMo) tách riêng: không vào két, không tính vào tiền phải có khi kết ca.
			add(result, (String) row[0], new CashTotalsDto(((Number) row[1]).intValue(), number(row[2]),
					number(row[3]), 0, 0, 0, number(row[4]), number(row[5])));
		}
		List<Object[]> exchanges = entityManager.createQuery("""
				select r.cashSession.sessionId,
				       sum(case when r.amountDueAtm = true then 0.0 else r.amountDue end),
				       sum(case when r.amountDueAtm = true then r.amountDue else 0.0 end)
				from ReturnOrder r
				where r.status = :approved and r.amountDue > 0 and r.cashSession.sessionId in :ids
				group by r.cashSession.sessionId
				""", Object[].class).setParameter("approved", ReturnStatus.APPROVED).setParameter("ids", sessionIds)
				.getResultList();
		for (Object[] row : exchanges) {
			add(result, (String) row[0], new CashTotalsDto(0, 0, 0, number(row[1]), number(row[2]), 0));
		}
		List<Object[]> drops = entityManager.createQuery("""
				select d.session.sessionId, sum(d.amount)
				from CashDrop d
				where d.session.sessionId in :ids
				group by d.session.sessionId
				""", Object[].class).setParameter("ids", sessionIds).getResultList();
		for (Object[] row : drops) {
			add(result, (String) row[0], new CashTotalsDto(0, 0, 0, 0, 0, number(row[1])));
		}
		// Phiếu chi, phiếu thu có hiệu lực (V17; phiếu đã huỷ không tính).
		List<Object[]> petty = entityManager.createQuery("""
				select p.session.sessionId,
				       sum(case when p.kind = :outgoing then p.amount else 0 end),
				       sum(case when p.kind = :incoming then p.amount else 0 end)
				from PettyCash p
				where p.status = :done and p.session.sessionId in :ids
				group by p.session.sessionId
				""", Object[].class).setParameter("ids", sessionIds).setParameter("outgoing", PettyCashKind.CASH_OUT)
				.setParameter("incoming", PettyCashKind.CASH_IN).setParameter("done", PettyCashStatus.DONE).getResultList();
		for (Object[] row : petty) {
			add(result, (String) row[0],
					new CashTotalsDto(0, 0, 0, 0, 0, 0, 0, 0, number(row[1]), number(row[2])));
		}
		return result;
	}

	private static void add(Map<String, CashTotalsDto> result, String sessionId, CashTotalsDto totals) {
		result.merge(sessionId, totals, CashTotalsDto::plus);
	}

	private static double number(Object value) {
		return value == null ? 0 : ((Number) value).doubleValue();
	}
}
