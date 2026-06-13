package com.omegabook.server.staff;

import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Component;

import com.omegabook.common.dto.auth.AccessDto;
import com.omegabook.common.enums.Permission;
import com.omegabook.common.error.ApiErrorCode;
import com.omegabook.server.access.AccessCalculator;
import com.omegabook.server.access.AccessService;
import com.omegabook.server.auth.CurrentEmployee;
import com.omegabook.server.common.ApiException;
import com.omegabook.server.domain.Employee;
import com.omegabook.server.repository.RoleAssignmentRepository;

/** Các chốt chặn khi quản lý nhân viên và phân quyền (docs/phan-quyen.md, mục 5). */
@Component
public class StaffGuard {

	private final AccessService accessService;
	private final RoleAssignmentRepository assignmentRepository;

	public StaffGuard(AccessService accessService, RoleAssignmentRepository assignmentRepository) {
		this.accessService = accessService;
		this.assignmentRepository = assignmentRepository;
	}

	/**
	 * Có quyền tại một phạm vi: cửa hàng ({@code storeId}) hoặc toàn chuỗi ({@code null}, cần có ở mọi cửa hàng).
	 * Không xét giới hạn "tại cửa hàng gốc": đây là quyền đem giao cho người khác.
	 */
	public boolean holds(AccessDto access, Permission permission, String storeId) {
		return storeId == null ? AccessCalculator.holdsEverywhere(access, permission, accessService.storeIds())
				: AccessCalculator.holdsAt(access, permission, storeId);
	}

	/** Có quyền đối với nhân viên thuộc một cửa hàng (nhân viên chưa có cửa hàng: cần quyền ở mọi cửa hàng). */
	public void requireFor(CurrentEmployee current, Permission permission, String employeeStoreId) {
		if (!holds(accessService.of(current), permission, employeeStoreId)) {
			throw AccessService.denied(permission, employeeStoreId);
		}
	}

	public boolean canFor(CurrentEmployee current, Permission permission, String employeeStoreId) {
		return holds(accessService.of(current), permission, employeeStoreId);
	}

	/** Người gọi phải có mọi quyền mà nhân viên kia có, ở mọi cửa hàng. */
	public void requireCovers(CurrentEmployee current, Employee target) {
		AccessDto actor = accessService.of(current);
		AccessDto other = accessService.compute(target);
		List<String> stores = accessService.storeIds();
		if (!AccessCalculator.covers(actor, other, stores)) {
			throw new ApiException(ApiErrorCode.EMPLOYEE_OUTRANKS,
					"Nhân viên " + target.getEmployeeId() + " có quyền vượt quá bạn; nhờ người có quyền cao hơn thực hiện",
					Map.of("employeeId", target.getEmployeeId()));
		}
	}

	public void requireNotSelf(CurrentEmployee current, Employee target) {
		if (current.employeeId().equals(target.getEmployeeId())) {
			throw new ApiException(ApiErrorCode.SELF_ACCESS_CHANGE);
		}
	}

	/** Không để hệ thống mất Quản trị cuối cùng đang làm việc. */
	public void requireNotLastAdmin(Employee target) {
		if (assignmentRepository.countActiveAdminsExcept(target.getEmployeeId()) == 0) {
			throw new ApiException(ApiErrorCode.LAST_ADMIN,
					"Nhân viên " + target.getEmployeeId() + " là Quản trị hệ thống cuối cùng đang làm việc",
					Map.of("employeeId", target.getEmployeeId()));
		}
	}

	public boolean isAdmin(Employee target) {
		return accessService.compute(target).admin();
	}
}
