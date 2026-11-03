package com.omegabook.server.pettycash;

import java.util.List;

import com.omegabook.common.dto.pettycash.PettyCashDto;
import com.omegabook.common.dto.pettycash.PettyCashEventDto;
import com.omegabook.server.domain.Employee;

final class PettyCashMapper {

	private PettyCashMapper() {
	}

	static PettyCashDto toDto(PettyCash p, List<PettyCashEvent> events) {
		return new PettyCashDto(p.getPettyCashId(), p.getKind(), p.getCategory(), p.getCategory().displayName(),
				p.getAmount(), p.getReason(), p.getCounterparty(), p.getReference(), p.getStatus(),
				p.getStore().getStoreId(), p.getStore().getName(), p.getRegister().getRegisterId(),
				p.getRegister().getName(), p.getSession().getSessionId(), p.getSession().isOpen(), p.getBusinessDate(),
				p.getCreatedAt(), id(p.getCreatedBy()), name(p.getCreatedBy()), id(p.getApprovedBy()),
				name(p.getApprovedBy()), p.getApprovedAt(), p.getVoidedAt(), id(p.getVoidedBy()), name(p.getVoidedBy()),
				p.getVoidReason(), events.stream().map(PettyCashMapper::toDto).toList());
	}

	static PettyCashEventDto toDto(PettyCashEvent e) {
		return new PettyCashEventDto(e.getAction(), e.getAt(), id(e.getEmployee()), name(e.getEmployee()),
				e.getNote());
	}

	private static String id(Employee employee) {
		return employee == null ? null : employee.getEmployeeId();
	}

	private static String name(Employee employee) {
		return employee == null ? null : employee.getName();
	}
}
