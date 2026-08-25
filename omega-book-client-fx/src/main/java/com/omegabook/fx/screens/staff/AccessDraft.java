package com.omegabook.fx.screens.staff;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import com.omegabook.common.dto.auth.AccessDto;
import com.omegabook.common.dto.inventory.StoreDto;
import com.omegabook.common.dto.staff.AccessRequest;
import com.omegabook.common.dto.staff.AssignmentRequest;
import com.omegabook.common.dto.staff.EmployeeAccessDto;
import com.omegabook.common.dto.staff.OverrideRequest;
import com.omegabook.common.dto.staff.PermissionOverrideDto;
import com.omegabook.common.dto.staff.RoleAssignmentDto;
import com.omegabook.common.dto.staff.RoleDto;
import com.omegabook.common.enums.Permission;

/**
 * Bản sửa phân công và quyền lẻ của một nhân viên (thay phần dữ liệu của {@code EmployeeAccessDialog}). Chỉ gửi lên
 * server khi lưu ({@link #request()}); quyền thực tế xem trước bằng {@link AccessMath} theo cùng quy tắc với server.
 * Kiểm tra trên máy như bản Swing: Quản trị chỉ ở phạm vi toàn chuỗi, không trùng phân công, không trùng quyền lẻ,
 * quyền toàn chuỗi chỉ đặt ở phạm vi toàn chuỗi. Các chốt chặn còn lại do server kiểm tra.
 */
public final class AccessDraft {

	/** Một phân công: vai trò tại cửa hàng hoặc toàn chuỗi ({@code storeId == null}). */
	public record Assignment(String roleId, String roleName, String storeId) {
	}

	/** Một quyền lẻ: cộng ({@code grant}) hoặc trừ, tại cửa hàng hoặc toàn chuỗi. */
	public record Adjustment(Permission permission, String storeId, boolean grant) {
	}

	private final String employeeId;
	private final String employeeName;
	private final String homeStoreId;
	private final Map<String, RoleDto> roles = new LinkedHashMap<>();
	private final Map<String, String> storeNames = new LinkedHashMap<>();
	private final List<Assignment> assignments = new ArrayList<>();
	private final List<Adjustment> adjustments = new ArrayList<>();
	private boolean dirty;

	public AccessDraft(EmployeeAccessDto access, List<RoleDto> roles, List<StoreDto> stores) {
		this.employeeId = access.employeeId();
		this.employeeName = access.employeeName();
		this.homeStoreId = access.homeStoreId();
		roles.forEach(role -> this.roles.put(role.roleId(), role));
		stores.forEach(store -> storeNames.put(store.storeId(), store.name()));
		reset(access);
	}

	/** Nạp lại theo dữ liệu server (khi mở và sau khi lưu). */
	public void reset(EmployeeAccessDto access) {
		assignments.clear();
		for (RoleAssignmentDto a : access.assignments()) {
			assignments.add(new Assignment(a.roleId(), a.roleName(), a.storeId()));
		}
		adjustments.clear();
		for (PermissionOverrideDto o : access.overrides()) {
			adjustments.add(new Adjustment(o.permission(), o.storeId(), o.grant()));
		}
		dirty = false;
	}

	public String employeeId() {
		return employeeId;
	}

	public String employeeName() {
		return employeeName;
	}

	public String homeStoreId() {
		return homeStoreId;
	}

	public List<Assignment> assignments() {
		return List.copyOf(assignments);
	}

	public List<Adjustment> adjustments() {
		return List.copyOf(adjustments);
	}

	public List<RoleDto> roles() {
		return List.copyOf(roles.values());
	}

	public List<String> storeIds() {
		return List.copyOf(storeNames.keySet());
	}

	public boolean isDirty() {
		return dirty;
	}

	/** "Toàn chuỗi" hoặc tên cửa hàng. */
	public String scope(String storeId) {
		return storeId == null ? "Toàn chuỗi" : storeNames.getOrDefault(storeId, storeId);
	}

	/** Thêm phân công; trả về lời nhắn lỗi hoặc {@code null} nếu đã thêm. */
	public String addAssignment(RoleDto role, String storeId) {
		if (role == null) {
			return "Vui lòng chọn vai trò";
		}
		if (role.admin() && storeId != null) {
			return "Quản trị hệ thống chỉ phân công ở phạm vi toàn chuỗi";
		}
		for (Assignment a : assignments) {
			if (a.roleId().equals(role.roleId()) && Objects.equals(a.storeId(), storeId)) {
				return "Nhân viên đã có vai trò này ở phạm vi đó";
			}
		}
		assignments.add(new Assignment(role.roleId(), role.name(), storeId));
		dirty = true;
		return null;
	}

	/** Thêm quyền lẻ; trả về lời nhắn lỗi hoặc {@code null} nếu đã thêm. */
	public String addAdjustment(Permission permission, String storeId, boolean grant) {
		if (permission == null) {
			return "Vui lòng chọn quyền";
		}
		if (!permission.storeScoped() && storeId != null) {
			return "Quyền \"" + permission.displayName() + "\" là quyền toàn chuỗi, chỉ đặt ở phạm vi toàn chuỗi";
		}
		for (Adjustment o : adjustments) {
			if (o.permission() == permission && Objects.equals(o.storeId(), storeId)) {
				return "Đã có quyền lẻ này ở phạm vi đó; gỡ trước khi thêm lại";
			}
		}
		adjustments.add(new Adjustment(permission, storeId, grant));
		dirty = true;
		return null;
	}

	public void removeAssignment(Assignment assignment) {
		if (assignments.remove(assignment)) {
			dirty = true;
		}
	}

	public void removeAdjustment(Adjustment adjustment) {
		if (adjustments.remove(adjustment)) {
			dirty = true;
		}
	}

	/** Thân yêu cầu {@code PUT /api/employees/{id}/access}. */
	public AccessRequest request() {
		return new AccessRequest(
				assignments.stream().map(a -> new AssignmentRequest(a.roleId(), a.storeId())).toList(),
				adjustments.stream().map(o -> new OverrideRequest(o.permission(), o.storeId(), o.grant())).toList());
	}

	/**
	 * Quyền thực tế xem trước theo bản đang sửa; {@code null} nếu không biết quyền của một vai trò được phân công (chưa
	 * tải được danh sách vai trò).
	 */
	public AccessDto preview() {
		List<AccessMath.RoleGrant> grants = new ArrayList<>();
		for (Assignment a : assignments) {
			RoleDto role = roles.get(a.roleId());
			if (role == null) {
				return null;
			}
			grants.add(new AccessMath.RoleGrant(role.permissions(), a.storeId(), role.admin()));
		}
		List<AccessMath.Adjustment> list = adjustments.stream()
				.map(o -> new AccessMath.Adjustment(o.permission(), o.storeId(), o.grant())).toList();
		return AccessMath.compute(homeStoreId, storeNames.keySet(), grants, list);
	}
}
