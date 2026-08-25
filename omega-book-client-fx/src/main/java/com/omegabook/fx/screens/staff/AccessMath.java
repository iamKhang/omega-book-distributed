package com.omegabook.fx.screens.staff;

import java.util.Collection;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.omegabook.common.dto.auth.AccessDto;
import com.omegabook.common.enums.Permission;

/**
 * Tính quyền thực tế trên máy, cùng quy tắc với server ({@code AccessCalculator}, docs/phan-quyen.md mục 2), để xem
 * trước khi đang sửa phân công (chưa lưu) và để biết người đang đăng nhập có giao được một quyền hay không. Chỉ để dễ
 * dùng: server tính lại và chặn khi lưu. Hàm thuần, không đụng giao diện.
 */
public final class AccessMath {

	/** Một phân công: quyền của vai trò tại cửa hàng ({@code storeId}) hoặc toàn chuỗi ({@code null}). */
	public record RoleGrant(Set<Permission> permissions, String storeId, boolean admin) {
	}

	/** Một quyền lẻ: cộng ({@code grant}) hoặc trừ. */
	public record Adjustment(Permission permission, String storeId, boolean grant) {
	}

	private AccessMath() {
	}

	/** Quyền thực tế từ phân công và quyền lẻ (Trừ luôn thắng Cộng; Quản trị toàn chuỗi có mọi quyền). */
	public static AccessDto compute(String homeStoreId, Collection<String> allStores, List<RoleGrant> roles,
			List<Adjustment> adjustments) {
		if (roles.stream().anyMatch(role -> role.admin() && role.storeId() == null)) {
			Map<String, Set<Permission>> stores = new HashMap<>();
			Set<Permission> storeScoped = storeScoped(EnumSet.allOf(Permission.class));
			allStores.forEach(store -> stores.put(store, storeScoped));
			return new AccessDto(true, homeStoreId, chainScoped(EnumSet.allOf(Permission.class)), stores);
		}
		Set<Permission> chain = EnumSet.noneOf(Permission.class);
		for (RoleGrant role : roles) {
			if (!role.admin()) {
				chain.addAll(chainScoped(role.permissions()));
			}
		}
		for (Adjustment adjustment : adjustments) {
			if (!adjustment.permission().storeScoped() && adjustment.storeId() == null && adjustment.grant()) {
				chain.add(adjustment.permission());
			}
		}
		for (Adjustment adjustment : adjustments) {
			if (!adjustment.permission().storeScoped() && adjustment.storeId() == null && !adjustment.grant()) {
				chain.remove(adjustment.permission());
			}
		}
		Map<String, Set<Permission>> stores = new HashMap<>();
		for (String store : allStores) {
			Set<Permission> permissions = EnumSet.noneOf(Permission.class);
			for (RoleGrant role : roles) {
				if (!role.admin() && appliesTo(role.storeId(), store)) {
					permissions.addAll(storeScoped(role.permissions()));
				}
			}
			for (Adjustment adjustment : adjustments) {
				if (adjustment.grant() && adjustment.permission().storeScoped()
						&& appliesTo(adjustment.storeId(), store)) {
					permissions.add(adjustment.permission());
				}
			}
			for (Adjustment adjustment : adjustments) {
				if (!adjustment.grant() && appliesTo(adjustment.storeId(), store)) {
					permissions.remove(adjustment.permission());
				}
			}
			if (!permissions.isEmpty()) {
				stores.put(store, permissions);
			}
		}
		return new AccessDto(false, homeStoreId, chain, stores);
	}

	/** Có quyền ở mọi cửa hàng (điều kiện để thêm quyền vào vai trò, giao ở phạm vi toàn chuỗi). */
	public static boolean holdsEverywhere(AccessDto access, Permission permission, Collection<String> allStores) {
		if (access == null) {
			return false;
		}
		if (access.admin()) {
			return true;
		}
		if (!permission.storeScoped()) {
			return access.chain().contains(permission);
		}
		return !allStores.isEmpty() && allStores.stream()
				.allMatch(store -> access.stores().getOrDefault(store, Set.of()).contains(permission));
	}

	/** Có quyền tại một phạm vi ({@code null}: toàn chuỗi), không xét giới hạn "tại cửa hàng gốc". */
	public static boolean holds(AccessDto access, Permission permission, String storeId,
			Collection<String> allStores) {
		if (storeId == null) {
			return holdsEverywhere(access, permission, allStores);
		}
		if (access == null) {
			return false;
		}
		if (access.admin()) {
			return true;
		}
		if (!permission.storeScoped()) {
			return access.chain().contains(permission);
		}
		return access.stores().getOrDefault(storeId, Set.of()).contains(permission);
	}

	/** Dùng được tại một cửa hàng (quyền toàn chuỗi thì không xét cửa hàng). */
	public static boolean usableAt(AccessDto access, Permission permission, String storeId) {
		return access != null && access.canAt(permission, storeId);
	}

	/** Phân công/quyền lẻ toàn chuỗi áp dụng cho mọi cửa hàng. */
	private static boolean appliesTo(String scopeStoreId, String store) {
		return scopeStoreId == null || scopeStoreId.equals(store);
	}

	private static Set<Permission> chainScoped(Set<Permission> permissions) {
		Set<Permission> result = EnumSet.noneOf(Permission.class);
		permissions.stream().filter(p -> !p.storeScoped()).forEach(result::add);
		return result;
	}

	private static Set<Permission> storeScoped(Set<Permission> permissions) {
		Set<Permission> result = EnumSet.noneOf(Permission.class);
		permissions.stream().filter(Permission::storeScoped).forEach(result::add);
		return result;
	}
}
