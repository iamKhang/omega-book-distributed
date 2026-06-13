package com.omegabook.server.staff;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.omegabook.common.dto.auth.AccessDto;
import com.omegabook.common.dto.staff.AccessRequest;
import com.omegabook.common.dto.staff.AssignmentRequest;
import com.omegabook.common.dto.staff.EmployeeAccessDto;
import com.omegabook.common.dto.staff.OverrideRequest;
import com.omegabook.common.dto.staff.PermissionOverrideDto;
import com.omegabook.common.dto.staff.RoleAssignmentDto;
import com.omegabook.common.enums.AccessAuditAction;
import com.omegabook.common.enums.Permission;
import com.omegabook.common.error.ApiErrorCode;
import com.omegabook.server.access.AccessService;
import com.omegabook.server.auth.CurrentEmployee;
import com.omegabook.server.common.ApiException;
import com.omegabook.server.common.FieldErrors;
import com.omegabook.server.common.TransactionRetry;
import com.omegabook.server.domain.Employee;
import com.omegabook.server.domain.PermissionOverride;
import com.omegabook.server.domain.Role;
import com.omegabook.server.domain.RoleAssignment;
import com.omegabook.server.domain.Store;
import com.omegabook.server.inventory.StoreContext;
import com.omegabook.server.repository.PermissionOverrideRepository;
import com.omegabook.server.repository.RoleAssignmentRepository;

import jakarta.persistence.EntityManager;

/** Phân công vai trò và quyền lẻ của một nhân viên. */
@Service
public class EmployeeAccessService {

	private final EmployeeService employeeService;
	private final RoleService roleService;
	private final RoleAssignmentRepository assignmentRepository;
	private final PermissionOverrideRepository overrideRepository;
	private final StoreContext storeContext;
	private final AccessService accessService;
	private final StaffGuard guard;
	private final AccessAuditService auditService;
	private final TransactionRetry transactionRetry;
	private final EntityManager entityManager;

	public EmployeeAccessService(EmployeeService employeeService, RoleService roleService,
			RoleAssignmentRepository assignmentRepository, PermissionOverrideRepository overrideRepository,
			StoreContext storeContext, AccessService accessService, StaffGuard guard, AccessAuditService auditService,
			TransactionRetry transactionRetry, EntityManager entityManager) {
		this.employeeService = employeeService;
		this.roleService = roleService;
		this.assignmentRepository = assignmentRepository;
		this.overrideRepository = overrideRepository;
		this.storeContext = storeContext;
		this.accessService = accessService;
		this.guard = guard;
		this.auditService = auditService;
		this.transactionRetry = transactionRetry;
		this.entityManager = entityManager;
	}

	@Transactional(readOnly = true)
	public EmployeeAccessDto get(CurrentEmployee current, String employeeId) {
		Employee employee = employeeService.find(employeeId);
		if (!current.employeeId().equals(employee.getEmployeeId())
				&& !guard.canFor(current, Permission.EMPLOYEE_VIEW, employee.getStoreId())) {
			guard.requireFor(current, Permission.ACCESS_ASSIGN, employee.getStoreId());
		}
		return toDto(employee);
	}

	/** Thay toàn bộ phân công và quyền lẻ; chỉ phần thay đổi phải qua các chốt chặn. */
	public EmployeeAccessDto update(CurrentEmployee current, String employeeId, AccessRequest request) {
		return transactionRetry.execute(() -> {
			Employee employee = employeeService.lock(employeeId);
			guard.requireNotSelf(current, employee);
			guard.requireCovers(current, employee);
			AccessDto actor = accessService.of(current);
			boolean wasAdmin = guard.isAdmin(employee);

			// Phân công: so khớp theo (vai trò, phạm vi).
			Map<String, RoleAssignment> existing = new LinkedHashMap<>();
			assignmentRepository.findByEmployee(employee.getEmployeeId())
					.forEach(a -> existing.put(key(a.getRole().getRoleId(), a.getStoreId()), a));
			Map<String, AssignmentRequest> wanted = new LinkedHashMap<>();
			for (int i = 0; i < request.assignments().size(); i++) {
				AssignmentRequest item = request.assignments().get(i);
				String store = blankToNull(item.storeId());
				if (wanted.put(key(item.roleId().trim(), store), item) != null) {
					throw FieldErrors.invalid("assignments[" + i + "]", "Phân công bị trùng");
				}
			}
			List<String> changes = new ArrayList<>();
			for (Map.Entry<String, RoleAssignment> entry : existing.entrySet()) {
				if (!wanted.containsKey(entry.getKey())) {
					RoleAssignment assignment = entry.getValue();
					requireAssign(actor, assignment.getStoreId());
					if (assignment.getRole().isAdmin() && !actor.admin()) {
						throw notHeld("Chỉ Quản trị hệ thống mới gỡ được vai trò Quản trị", Permission.ROLE_MANAGE);
					}
					changes.add("− Vai trò " + assignment.getRole().getName() + " tại "
							+ AccessText.scope(assignment.getStoreId()));
					assignmentRepository.delete(assignment);
				}
			}
			int index = 0;
			for (Map.Entry<String, AssignmentRequest> entry : wanted.entrySet()) {
				String field = "assignments[" + index++ + "]";
				if (existing.containsKey(entry.getKey())) {
					continue;
				}
				AssignmentRequest item = entry.getValue();
				Role role = roleService.find(item.roleId());
				Store store = item.storeId() == null || item.storeId().isBlank() ? null
						: storeContext.find(item.storeId());
				String storeId = store == null ? null : store.getStoreId();
				if (role.isAdmin() && store != null) {
					throw FieldErrors.invalid(field, "Quản trị hệ thống chỉ phân công ở phạm vi toàn chuỗi");
				}
				requireAssign(actor, storeId);
				if (role.isAdmin() && !actor.admin()) {
					throw notHeld("Chỉ Quản trị hệ thống mới giao được vai trò Quản trị", Permission.ROLE_MANAGE);
				}
				for (Permission permission : role.getPermissions()) {
					if (!guard.holds(actor, permission, storeId)) {
						throw notHeld("Vai trò \"" + role.getName() + "\" có quyền \"" + permission.displayName()
								+ "\" mà bạn không có tại " + AccessText.scope(storeId), permission);
					}
				}
				entityManager.persist(new RoleAssignment(employee, role, store));
				changes.add("+ Vai trò " + role.getName() + " tại " + AccessText.scope(storeId));
			}

			// Quyền lẻ: so khớp theo (quyền, phạm vi); đổi cộng ↔ trừ = gỡ rồi thêm.
			Map<String, PermissionOverride> existingOverrides = new HashMap<>();
			overrideRepository.findByEmployee(employee.getEmployeeId())
					.forEach(o -> existingOverrides.put(key(o.getPermission().name(), o.getStoreId()), o));
			Map<String, OverrideRequest> wantedOverrides = new LinkedHashMap<>();
			for (int i = 0; i < request.overrides().size(); i++) {
				OverrideRequest item = request.overrides().get(i);
				String store = blankToNull(item.storeId());
				if (!item.permission().storeScoped() && store != null) {
					throw FieldErrors.invalid("overrides[" + i + "]",
							"Quyền \"" + item.permission().displayName() + "\" là quyền toàn chuỗi, chỉ đặt ở phạm vi toàn chuỗi");
				}
				if (wantedOverrides.put(key(item.permission().name(), store), item) != null) {
					throw FieldErrors.invalid("overrides[" + i + "]", "Quyền lẻ bị trùng");
				}
			}
			for (Map.Entry<String, PermissionOverride> entry : existingOverrides.entrySet()) {
				OverrideRequest item = wantedOverrides.get(entry.getKey());
				PermissionOverride override = entry.getValue();
				if (item == null || item.grant() != override.isGrant()) {
					requireAssign(actor, override.getStoreId());
					changes.add("− " + (override.isGrant() ? "Cộng" : "Trừ") + " quyền "
							+ override.getPermission().displayName() + " tại " + AccessText.scope(override.getStoreId()));
					overrideRepository.delete(override);
				}
			}
			overrideRepository.flush();
			for (Map.Entry<String, OverrideRequest> entry : wantedOverrides.entrySet()) {
				OverrideRequest item = entry.getValue();
				PermissionOverride old = existingOverrides.get(entry.getKey());
				if (old != null && old.isGrant() == item.grant()) {
					continue;
				}
				Store store = item.storeId() == null || item.storeId().isBlank() ? null
						: storeContext.find(item.storeId());
				String storeId = store == null ? null : store.getStoreId();
				requireAssign(actor, storeId);
				if (item.grant() && !guard.holds(actor, item.permission(), storeId)) {
					throw notHeld("Bạn không có quyền \"" + item.permission().displayName() + "\" tại "
							+ AccessText.scope(storeId) + " nên không cộng quyền này cho người khác được",
							item.permission());
				}
				entityManager.persist(new PermissionOverride(employee, item.permission(), store, item.grant()));
				changes.add("+ " + (item.grant() ? "Cộng" : "Trừ") + " quyền " + item.permission().displayName()
						+ " tại " + AccessText.scope(storeId));
			}
			entityManager.flush();

			if (wasAdmin && employee.isActive() && !guard.isAdmin(employee)) {
				guard.requireNotLastAdmin(employee);
			}
			if (!changes.isEmpty()) {
				auditService.record(current.employeeId(), AccessAuditAction.ACCESS_CHANGED, employee.getEmployeeId(),
						null, null, String.join("; ", changes));
			}
			accessService.invalidate();
			return toDto(employee);
		});
	}

	/** Sửa phân công, quyền lẻ tại một phạm vi cần quyền "Phân công" ở phạm vi đó. */
	private void requireAssign(AccessDto actor, String storeId) {
		if (!guard.holds(actor, Permission.ACCESS_ASSIGN, storeId)) {
			throw AccessService.denied(Permission.ACCESS_ASSIGN, storeId);
		}
	}

	private static ApiException notHeld(String message, Permission permission) {
		return new ApiException(ApiErrorCode.PERMISSION_NOT_HELD, message, Map.of("permission", permission.name()));
	}

	private EmployeeAccessDto toDto(Employee employee) {
		List<RoleAssignmentDto> assignments = assignmentRepository.findByEmployee(employee.getEmployeeId()).stream()
				.map(a -> new RoleAssignmentDto(a.getRole().getRoleId(), a.getRole().getName(), a.getStoreId(),
						a.getStore() == null ? null : a.getStore().getName()))
				.sorted(Comparator.comparing((RoleAssignmentDto a) -> Objects.toString(a.storeId(), ""))
						.thenComparing(RoleAssignmentDto::roleName))
				.toList();
		List<PermissionOverrideDto> overrides = overrideRepository.findByEmployee(employee.getEmployeeId()).stream()
				.map(o -> new PermissionOverrideDto(o.getPermission(), o.getStoreId(),
						o.getStore() == null ? null : o.getStore().getName(), o.isGrant()))
				.sorted(Comparator.comparing(PermissionOverrideDto::permission)
						.thenComparing(o -> Objects.toString(o.storeId(), "")))
				.toList();
		return new EmployeeAccessDto(employee.getEmployeeId(), employee.getName(), employee.getStoreId(), assignments,
				overrides, accessService.compute(employee));
	}

	private static String key(String id, String storeId) {
		return id + "@" + (storeId == null ? "" : storeId);
	}

	private static String blankToNull(String value) {
		return value == null || value.isBlank() ? null : value.trim();
	}
}
