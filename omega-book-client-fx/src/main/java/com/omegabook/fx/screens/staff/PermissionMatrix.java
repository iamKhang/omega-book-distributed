package com.omegabook.fx.screens.staff;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

import com.omegabook.common.dto.staff.RoleDto;
import com.omegabook.common.enums.Permission;
import com.omegabook.common.enums.PermissionGroup;

/**
 * Ma trận quyền của các vai trò khi đang sửa (thay {@code MatrixModel} của Swing): bản sửa của từng vai trò, vai trò
 * nào đổi chưa lưu, chọn cả nhóm, lọc theo chữ. Ô nào không sửa được và vì sao:
 * <ul>
 * <li>{@link Lock#ADMIN}: vai trò Quản trị hệ thống luôn có mọi quyền, không sửa được;</li>
 * <li>{@link Lock#READ_ONLY}: người dùng không có quyền "Quản lý vai trò";</li>
 * <li>{@link Lock#NOT_HELD}: thêm quyền mà người dùng không có ở mọi cửa hàng (server báo
 * {@code PERMISSION_NOT_HELD}). Bỏ quyền thì luôn được; tích lại quyền vai trò vốn có cũng được (server chỉ xét quyền
 * thêm mới).</li>
 * </ul>
 * Hàm thuần, không đụng giao diện; chạy trên luồng JavaFX.
 */
public final class PermissionMatrix {

	/** Lí do một ô không sửa được. */
	public enum Lock {
		NONE, ADMIN, READ_ONLY, NOT_HELD
	}

	/** Trạng thái chọn của cả một nhóm (trong các quyền đang hiện). */
	public enum GroupState {
		ALL, SOME, NONE
	}

	/** Một nhóm quyền và các quyền của nhóm theo thứ tự khai báo. */
	public record Group(PermissionGroup group, List<Permission> permissions) {
	}

	private final boolean canManage;
	private final Predicate<Permission> heldEverywhere;
	private final Map<String, RoleDto> roles = new LinkedHashMap<>();
	private final Map<String, EnumSet<Permission>> working = new LinkedHashMap<>();
	private final Set<String> dirty = new LinkedHashSet<>();

	/**
	 * @param canManage      người dùng có quyền "Quản lý vai trò"
	 * @param heldEverywhere người dùng có quyền đó ở mọi cửa hàng (được thêm vào vai trò)
	 */
	public PermissionMatrix(boolean canManage, Predicate<Permission> heldEverywhere) {
		this.canManage = canManage;
		this.heldEverywhere = heldEverywhere;
	}

	/** Mọi nhóm, mỗi nhóm các quyền của nó. */
	public static List<Group> groups() {
		return groups(null);
	}

	/** Các nhóm có quyền khớp chữ tìm (tên, mã hoặc tên nhóm; không dấu, không phân biệt hoa thường). */
	public static List<Group> groups(String filter) {
		String needle = fold(filter);
		List<Group> result = new ArrayList<>();
		for (PermissionGroup group : PermissionGroup.values()) {
			boolean groupMatches = !needle.isEmpty() && fold(group.displayName()).contains(needle);
			List<Permission> permissions = new ArrayList<>();
			for (Permission permission : Permission.values()) {
				if (permission.group() == group && (needle.isEmpty() || groupMatches
						|| fold(permission.displayName()).contains(needle)
						|| fold(permission.name()).contains(needle))) {
					permissions.add(permission);
				}
			}
			if (!permissions.isEmpty()) {
				result.add(new Group(group, List.copyOf(permissions)));
			}
		}
		return result;
	}

	/** Bỏ dấu, chữ thường, gạch dưới thành khoảng trắng. */
	static String fold(String text) {
		if (text == null) {
			return "";
		}
		String plain = Normalizer.normalize(text.trim(), Normalizer.Form.NFD).replaceAll("\\p{M}+", "")
				.replace('đ', 'd').replace('Đ', 'D').replace('_', ' ');
		return plain.toLowerCase(Locale.ROOT);
	}

	/** Nạp lại các vai trò từ server, bỏ mọi thay đổi chưa lưu. */
	public void setRoles(List<RoleDto> values) {
		roles.clear();
		working.clear();
		dirty.clear();
		for (RoleDto role : values) {
			roles.put(role.roleId(), role);
			working.put(role.roleId(), copy(role.permissions()));
		}
	}

	private static EnumSet<Permission> copy(Set<Permission> permissions) {
		EnumSet<Permission> result = EnumSet.noneOf(Permission.class);
		if (permissions != null) {
			result.addAll(permissions);
		}
		return result;
	}

	public List<RoleDto> roles() {
		return List.copyOf(roles.values());
	}

	public RoleDto role(String roleId) {
		return roles.get(roleId);
	}

	public boolean canManage() {
		return canManage;
	}

	/** Bản đang sửa của vai trò (bản sao). */
	public Set<Permission> permissionsOf(String roleId) {
		EnumSet<Permission> value = working.get(roleId);
		return value == null ? EnumSet.noneOf(Permission.class) : EnumSet.copyOf(value);
	}

	public boolean has(String roleId, Permission permission) {
		EnumSet<Permission> value = working.get(roleId);
		return value != null && value.contains(permission);
	}

	/** Ô có khác bản đã lưu không. */
	public boolean changed(String roleId, Permission permission) {
		RoleDto role = roles.get(roleId);
		return role != null && role.permissions().contains(permission) != has(roleId, permission);
	}

	/** Vì sao ô không sửa được ({@link Lock#NONE}: sửa được). */
	public Lock lock(String roleId, Permission permission) {
		RoleDto role = roles.get(roleId);
		if (role == null) {
			return Lock.READ_ONLY;
		}
		if (role.admin()) {
			return Lock.ADMIN;
		}
		if (!canManage) {
			return Lock.READ_ONLY;
		}
		if (!has(roleId, permission) && !role.permissions().contains(permission)
				&& !heldEverywhere.test(permission)) {
			return Lock.NOT_HELD;
		}
		return Lock.NONE;
	}

	/** Tích/bỏ tích; {@code false} nếu ô không sửa được (không đổi gì). */
	public boolean set(String roleId, Permission permission, boolean value) {
		if (lock(roleId, permission) != Lock.NONE) {
			return false;
		}
		EnumSet<Permission> permissions = working.get(roleId);
		if (value) {
			permissions.add(permission);
		} else {
			permissions.remove(permission);
		}
		if (permissions.equals(copy(roles.get(roleId).permissions()))) {
			dirty.remove(roleId);
		} else {
			dirty.add(roleId);
		}
		return true;
	}

	/** Trạng thái chọn của các quyền {@code permissions} (thường là quyền đang hiện của một nhóm). */
	public GroupState state(String roleId, List<Permission> permissions) {
		long on = permissions.stream().filter(p -> has(roleId, p)).count();
		return on == 0 ? GroupState.NONE : on == permissions.size() ? GroupState.ALL : GroupState.SOME;
	}

	/**
	 * Chọn hoặc bỏ cả nhóm: chỉ đổi các ô sửa được (ô bị khoá giữ nguyên).
	 *
	 * @return số ô đã đổi
	 */
	public int setAll(String roleId, List<Permission> permissions, boolean value) {
		int count = 0;
		for (Permission permission : permissions) {
			if (has(roleId, permission) != value && set(roleId, permission, value)) {
				count++;
			}
		}
		return count;
	}

	/** Số ô trong {@code permissions} không sửa được vì thiếu quyền (để báo khi chọn cả nhóm). */
	public long notHeld(String roleId, List<Permission> permissions) {
		return permissions.stream().filter(p -> lock(roleId, p) == Lock.NOT_HELD).count();
	}

	public boolean isDirty() {
		return !dirty.isEmpty();
	}

	public boolean isDirty(String roleId) {
		return dirty.contains(roleId);
	}

	/** Các vai trò có thay đổi chưa lưu, theo thứ tự danh sách. */
	public List<RoleDto> dirtyRoles() {
		return roles.values().stream().filter(role -> dirty.contains(role.roleId())).toList();
	}

	/** Quyền thêm mới so với bản đã lưu. */
	public Set<Permission> added(String roleId) {
		EnumSet<Permission> result = copy(permissionsOf(roleId));
		result.removeAll(roles.get(roleId).permissions());
		return result;
	}

	/** Quyền bị bỏ so với bản đã lưu. */
	public Set<Permission> removed(String roleId) {
		EnumSet<Permission> result = copy(roles.get(roleId).permissions());
		result.removeAll(working.get(roleId));
		return result;
	}

	/** Bỏ thay đổi của một vai trò. */
	public void discard(String roleId) {
		RoleDto role = roles.get(roleId);
		if (role != null) {
			working.put(roleId, copy(role.permissions()));
			dirty.remove(roleId);
		}
	}

	/** Bỏ mọi thay đổi chưa lưu. */
	public void discardAll() {
		for (String roleId : List.copyOf(dirty)) {
			discard(roleId);
		}
	}

	/** Thay một vai trò vừa được server lưu (giữ thay đổi chưa lưu của vai trò khác). */
	public void saved(RoleDto role) {
		roles.put(role.roleId(), role);
		working.put(role.roleId(), copy(role.permissions()));
		dirty.remove(role.roleId());
	}

	/** Bỏ một vai trò vừa bị xoá trên server (giữ thay đổi chưa lưu của vai trò khác). */
	public void remove(String roleId) {
		roles.remove(roleId);
		working.remove(roleId);
		dirty.remove(roleId);
	}
}
