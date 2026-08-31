package com.omegabook.server.staff;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.omegabook.common.dto.common.PageResponse;
import com.omegabook.common.dto.staff.LoginSessionDto;
import com.omegabook.common.enums.Permission;
import com.omegabook.common.enums.SessionEndReason;
import com.omegabook.common.error.ApiErrorCode;
import com.omegabook.server.access.AccessService;
import com.omegabook.server.access.StoreScope;
import com.omegabook.server.auth.CurrentEmployee;
import com.omegabook.server.common.ApiException;
import com.omegabook.server.common.FieldErrors;
import com.omegabook.server.common.Paging;
import com.omegabook.server.common.TransactionRetry;
import com.omegabook.server.domain.Employee;
import com.omegabook.server.domain.Shift;
import com.omegabook.server.domain.Store;
import com.omegabook.server.inventory.DocumentAccess;
import com.omegabook.server.inventory.StoreContext;
import com.omegabook.server.repository.EmployeeRepository;
import com.omegabook.server.repository.ShiftRepository;

import jakarta.persistence.EntityManager;
import jakarta.persistence.criteria.JoinType;
import jakarta.persistence.criteria.Predicate;

/**
 * Phiên đăng nhập của nhân viên: xem theo cửa hàng (cửa hàng gốc lúc đăng nhập) và đăng xuất từ xa. Phiên trước giai
 * đoạn 7 không ghi cửa hàng, chỉ người xem được mọi cửa hàng mới thấy.
 */
@Service
public class LoginSessionService {

	private final ShiftRepository shiftRepository;
	private final EmployeeRepository employeeRepository;
	private final StoreContext storeContext;
	private final AccessService accessService;
	private final StaffGuard guard;
	private final TransactionRetry transactionRetry;
	private final EntityManager entityManager;
	private final Clock clock;

	public LoginSessionService(ShiftRepository shiftRepository, EmployeeRepository employeeRepository,
			StoreContext storeContext, AccessService accessService, StaffGuard guard, TransactionRetry transactionRetry,
			EntityManager entityManager, Clock clock) {
		this.shiftRepository = shiftRepository;
		this.employeeRepository = employeeRepository;
		this.storeContext = storeContext;
		this.accessService = accessService;
		this.guard = guard;
		this.transactionRetry = transactionRetry;
		this.entityManager = entityManager;
		this.clock = clock;
	}

	@Transactional(readOnly = true)
	public PageResponse<LoginSessionDto> search(CurrentEmployee current, String storeId, String employeeId,
			LocalDate from, LocalDate to, boolean openOnly, int page, int size) {
		StoreScope scope = accessService.listScope(current, Permission.SHIFT_VIEW, storeId);
		var pageable = Paging.of(page, size, Sort.by(Sort.Direction.DESC, "startedAt").and(Sort.by("shiftId")));
		Specification<Shift> spec = (root, q, cb) -> {
			if (Long.class != q.getResultType()) {
				root.fetch("store", JoinType.LEFT);
				root.fetch("endedBy", JoinType.LEFT);
			}
			List<Predicate> predicates = new ArrayList<>();
			scope.restrict(predicates, cb, root.get("store").get("storeId"));
			String employee = DocumentAccess.blankToNull(employeeId);
			if (employee != null) {
				predicates.add(cb.equal(root.get("accountId"), employee));
			}
			if (openOnly) {
				predicates.add(cb.isNull(root.get("endedAt")));
			}
			DocumentAccess.addDateRange(predicates, cb, root.get("startedAt"), from, to);
			return cb.and(predicates.toArray(Predicate[]::new));
		};
		return Paging.toResponse(shiftRepository.findAll(spec, pageable), shifts -> toDtos(current, shifts));
	}

	/** Quản lý đăng xuất từ xa một phiên: máy kia gọi API kế tiếp thì bị đưa về màn hình đăng nhập. */
	public LoginSessionDto end(CurrentEmployee current, String sessionId) {
		return transactionRetry.execute(() -> {
			String id = sessionId == null ? "" : sessionId.trim().toUpperCase(Locale.ROOT);
			Shift shift = shiftRepository.findForUpdate(id)
					.orElseThrow(() -> new ApiException(ApiErrorCode.LOGIN_SESSION_NOT_FOUND,
							"Không tìm thấy phiên đăng nhập " + id, Map.of("sessionId", id)));
			if (shift.getAccountId().equals(current.employeeId())) {
				throw FieldErrors.invalid("sessionId", "Đây là phiên của bạn, hãy dùng chức năng Đăng xuất");
			}
			Employee employee = employeeRepository.findWithStore(shift.getAccountId()).orElse(null);
			String storeId = shift.getStore() != null ? shift.getStore().getStoreId()
					: employee == null ? null : employee.getStoreId();
			guard.requireFor(current, Permission.EMPLOYEE_MANAGE, storeId);
			if (employee != null) {
				guard.requireCovers(current, employee);
			}
			if (!shift.isOpen()) {
				throw new ApiException(ApiErrorCode.INVALID_DOCUMENT_STATUS, "Phiên " + id + " đã kết thúc",
						Map.of("sessionId", id));
			}
			shift.close(LocalDateTime.now(clock), SessionEndReason.ENDED_BY_MANAGER, storeContext.employee(current));
			entityManager.flush();
			return toDtos(current, List.of(shift)).get(0);
		});
	}

	private List<LoginSessionDto> toDtos(CurrentEmployee current, List<Shift> shifts) {
		Set<String> ids = new HashSet<>();
		shifts.forEach(shift -> ids.add(shift.getAccountId()));
		Map<String, Employee> employees = employeeRepository.findAllById(ids).stream()
				.collect(Collectors.toMap(Employee::getEmployeeId, Function.identity()));
		return shifts.stream().map(shift -> {
			Employee employee = employees.get(shift.getAccountId());
			Store store = shift.getStore();
			return new LoginSessionDto(shift.getShiftId(), shift.getAccountId(),
					employee == null ? null : employee.getName(), store == null ? null : store.getStoreId(),
					store == null ? null : store.getName(), shift.getStartedAt(), shift.getEndedAt(),
					shift.getClientAddress(), shift.getEndReason(), DocumentAccess.name(shift.getEndedBy()),
					shift.getShiftId().equals(current.shiftId()), shift.getClientApp(), shift.getClientVersion(),
					shift.getClientPlatform());
		}).toList();
	}
}
