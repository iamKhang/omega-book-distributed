package com.omegabook.server.staff;

import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.omegabook.common.dto.auth.AccessDto;
import com.omegabook.common.dto.staff.RoleDto;
import com.omegabook.common.dto.staff.RoleRequest;
import com.omegabook.common.enums.AccessAuditAction;
import com.omegabook.common.enums.Permission;
import com.omegabook.common.error.ApiErrorCode;
import com.omegabook.server.access.AccessCalculator;
import com.omegabook.server.access.AccessService;
import com.omegabook.server.auth.CurrentEmployee;
import com.omegabook.server.common.ApiException;
import com.omegabook.server.common.SequentialIds;
import com.omegabook.server.common.TransactionRetry;
import com.omegabook.server.domain.Role;
import com.omegabook.server.repository.RoleAssignmentRepository;
import com.omegabook.server.repository.RoleRepository;

/** Tạo, sửa, xoá vai trò (docs/phan-quyen.md, mục 5). */
@Service
public class RoleService {

	private static final String ID_PREFIX = "VT";

	private final RoleRepository roleRepository;
	private final RoleAssignmentRepository assignmentRepository;
	private final AccessService accessService;
	private final AccessAuditService auditService;
	private final TransactionRetry transactionRetry;

	public RoleService(RoleRepository roleRepository, RoleAssignmentRepository assignmentRepository,
			AccessService accessService, AccessAuditService auditService, TransactionRetry transactionRetry) {
		this.roleRepository = roleRepository;
		this.assignmentRepository = assignmentRepository;
		this.accessService = accessService;
		this.auditService = auditService;
		this.transactionRetry = transactionRetry;
	}

	@Transactional(readOnly = true)
	public List<RoleDto> list() {
		Map<String, Long> counts = new HashMap<>();
		for (Object[] row : assignmentRepository.countByRole()) {
			counts.put((String) row[0], ((Number) row[1]).longValue());
		}
		return roleRepository.findAllOrdered().stream().map(role -> toDto(role, counts.getOrDefault(role.getRoleId(), 0L)))
				.toList();
	}

	@Transactional(readOnly = true)
	public RoleDto get(String roleId) {
		Role role = find(roleId);
		return toDto(role, assignmentRepository.countByRoleRoleId(role.getRoleId()));
	}

	public RoleDto create(CurrentEmployee current, RoleRequest request) {
		return transactionRetry.execute(() -> {
			String name = request.name().trim();
			requireUniqueName(name, null);
			Set<Permission> permissions = permissions(request);
			requireHeldEverywhere(current, permissions);
			List<String> last = roleRepository.findIdsWithPrefix(ID_PREFIX, Limit.of(1));
			Role role = Role.create(SequentialIds.next(ID_PREFIX, last.isEmpty() ? null : last.get(0)), name,
					blankToNull(request.description()), permissions);
			roleRepository.save(role);
			auditService.record(current.employeeId(), AccessAuditAction.ROLE_CREATED, null, role.getRoleId(),
					role.getName(), "Tạo vai trò \"" + name + "\" với " + permissions.size() + " quyền: "
							+ AccessText.permissions(permissions));
			return toDto(role, 0);
		});
	}

	public RoleDto update(CurrentEmployee current, String roleId, RoleRequest request) {
		RoleDto result = transactionRetry.execute(() -> {
			Role role = lockEditable(roleId);
			String name = request.name().trim();
			requireUniqueName(name, role.getRoleId());
			Set<Permission> permissions = permissions(request);
			Set<Permission> before = EnumSet.noneOf(Permission.class);
			before.addAll(role.getPermissions());
			Set<Permission> added = EnumSet.copyOf(permissions);
			added.removeAll(before);
			Set<Permission> removed = EnumSet.copyOf(before);
			removed.removeAll(permissions);
			// Thêm quyền vào vai trò = giao quyền cho mọi người giữ vai trò, ở mọi nơi họ được phân công.
			requireHeldEverywhere(current, added);

			StringBuilder detail = new StringBuilder();
			if (!name.equals(role.getName())) {
				detail.append("Đổi tên \"").append(role.getName()).append("\" thành \"").append(name).append("\". ");
			}
			if (!added.isEmpty()) {
				detail.append("Thêm quyền: ").append(AccessText.permissions(added)).append(". ");
			}
			if (!removed.isEmpty()) {
				detail.append("Bỏ quyền: ").append(AccessText.permissions(removed)).append(". ");
			}
			role.update(name, blankToNull(request.description()), permissions);
			roleRepository.flush();
			if (!detail.isEmpty()) {
				auditService.record(current.employeeId(), AccessAuditAction.ROLE_UPDATED, null, role.getRoleId(),
						role.getName(), detail.toString().trim());
			}
			accessService.invalidate();
			return toDto(role, assignmentRepository.countByRoleRoleId(role.getRoleId()));
		});
		return result;
	}

	public void delete(CurrentEmployee current, String roleId) {
		transactionRetry.execute(() -> {
			Role role = lockEditable(roleId);
			long assignments = assignmentRepository.countByRoleRoleId(role.getRoleId());
			if (assignments > 0) {
				throw new ApiException(ApiErrorCode.ROLE_IN_USE,
						"Vai trò \"" + role.getName() + "\" đang có " + assignments
								+ " phân công, hãy gỡ các phân công trước khi xoá",
						Map.of("roleId", role.getRoleId(), "assignments", assignments));
			}
			auditService.record(current.employeeId(), AccessAuditAction.ROLE_DELETED, null, role.getRoleId(),
					role.getName(), "Xoá vai trò \"" + role.getName() + "\"");
			roleRepository.delete(role);
			roleRepository.flush();
			accessService.invalidate();
			return null;
		});
	}

	Role find(String roleId) {
		String id = roleId == null ? "" : roleId.trim();
		return roleRepository.findById(id).orElseThrow(() -> new ApiException(ApiErrorCode.ROLE_NOT_FOUND,
				"Không tìm thấy vai trò " + id, Map.of("roleId", id)));
	}

	private Role lockEditable(String roleId) {
		String id = roleId == null ? "" : roleId.trim();
		Role role = roleRepository.findForUpdate(id).orElseThrow(() -> new ApiException(ApiErrorCode.ROLE_NOT_FOUND,
				"Không tìm thấy vai trò " + id, Map.of("roleId", id)));
		if (role.isAdmin()) {
			throw new ApiException(ApiErrorCode.ADMIN_ROLE_LOCKED);
		}
		return role;
	}

	private void requireUniqueName(String name, String exceptRoleId) {
		roleRepository.findByNameIgnoreCase(name).filter(other -> !other.getRoleId().equals(exceptRoleId))
				.ifPresent(other -> {
					throw new ApiException(ApiErrorCode.ROLE_NAME_TAKEN, "Tên vai trò \"" + name + "\" đã được dùng",
							Map.of("roleId", other.getRoleId()));
				});
	}

	private void requireHeldEverywhere(CurrentEmployee current, Set<Permission> permissions) {
		AccessDto actor = accessService.of(current);
		List<String> stores = accessService.storeIds();
		Set<Permission> missing = permissions.stream()
				.filter(p -> !AccessCalculator.holdsEverywhere(actor, p, stores))
				.collect(Collectors.toCollection(() -> EnumSet.noneOf(Permission.class)));
		if (!missing.isEmpty()) {
			throw new ApiException(ApiErrorCode.PERMISSION_NOT_HELD,
					"Bạn chỉ đưa vào vai trò được những quyền mình có ở mọi cửa hàng; còn thiếu: "
							+ AccessText.permissions(missing),
					Map.of("permissions", missing.stream().map(Enum::name).toList()));
		}
	}

	private static Set<Permission> permissions(RoleRequest request) {
		Set<Permission> permissions = EnumSet.noneOf(Permission.class);
		request.permissions().stream().filter(p -> p != null).forEach(permissions::add);
		return permissions;
	}

	private static String blankToNull(String value) {
		return value == null || value.isBlank() ? null : value.trim();
	}

	static RoleDto toDto(Role role, long assignments) {
		return new RoleDto(role.getRoleId(), role.getName(), role.getDescription(), role.isAdmin(),
				role.isAdmin() ? EnumSet.allOf(Permission.class) : role.getPermissions(), assignments);
	}
}
