package com.omegabook.server.staff;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.omegabook.common.dto.common.PageResponse;
import com.omegabook.common.dto.staff.AccessAuditDto;
import com.omegabook.common.enums.AccessAuditAction;
import com.omegabook.server.common.Paging;
import com.omegabook.server.domain.AccessAudit;
import com.omegabook.server.domain.Employee;
import com.omegabook.server.inventory.DocumentAccess;
import com.omegabook.server.repository.AccessAuditRepository;
import com.omegabook.server.repository.EmployeeRepository;

import jakarta.persistence.criteria.Predicate;

/** Nhật ký phân quyền: ghi trong cùng transaction với thay đổi, đọc cho màn hình Vai trò và quyền. */
@Service
public class AccessAuditService {

	private final AccessAuditRepository auditRepository;
	private final EmployeeRepository employeeRepository;
	private final Clock clock;

	public AccessAuditService(AccessAuditRepository auditRepository, EmployeeRepository employeeRepository,
			Clock clock) {
		this.auditRepository = auditRepository;
		this.employeeRepository = employeeRepository;
		this.clock = clock;
	}

	public void record(String actorId, AccessAuditAction action, String employeeId, String roleId, String roleName,
			String detail) {
		auditRepository.save(new AccessAudit(LocalDateTime.now(clock), actorId, action, employeeId, roleId, roleName,
				detail));
	}

	@Transactional(readOnly = true)
	public PageResponse<AccessAuditDto> search(String employeeId, String roleId, AccessAuditAction action,
			LocalDate from, LocalDate to, int page, int size) {
		var pageable = Paging.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt", "id"));
		Specification<AccessAudit> spec = (root, q, cb) -> {
			List<Predicate> predicates = new ArrayList<>();
			if (employeeId != null && !employeeId.isBlank()) {
				String id = employeeId.trim();
				predicates.add(cb.or(cb.equal(root.get("employeeId"), id), cb.equal(root.get("actorId"), id)));
			}
			if (roleId != null && !roleId.isBlank()) {
				predicates.add(cb.equal(root.get("roleId"), roleId.trim()));
			}
			if (action != null) {
				predicates.add(cb.equal(root.get("action"), action));
			}
			DocumentAccess.addDateRange(predicates, cb, root.get("createdAt"), from, to);
			return cb.and(predicates.toArray(Predicate[]::new));
		};
		return Paging.toResponse(auditRepository.findAll(spec, pageable), this::toDtos);
	}

	private List<AccessAuditDto> toDtos(List<AccessAudit> audits) {
		Set<String> ids = new HashSet<>();
		audits.forEach(audit -> {
			if (audit.getActorId() != null) {
				ids.add(audit.getActorId());
			}
			if (audit.getEmployeeId() != null) {
				ids.add(audit.getEmployeeId());
			}
		});
		Map<String, String> names = employeeRepository.findAllById(ids).stream()
				.collect(Collectors.toMap(Employee::getEmployeeId, e -> e.getName() == null ? "" : e.getName()));
		Function<String, String> name = id -> id == null ? null : names.get(id);
		return audits.stream()
				.map(a -> new AccessAuditDto(a.getId(), a.getCreatedAt(), a.getActorId(), name.apply(a.getActorId()),
						a.getAction(), a.getEmployeeId(), name.apply(a.getEmployeeId()), a.getRoleId(),
						a.getRoleName(), a.getDetail()))
				.toList();
	}
}
