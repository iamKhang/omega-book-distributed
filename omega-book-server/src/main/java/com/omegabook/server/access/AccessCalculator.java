package com.omegabook.server.access;

import java.util.Collection;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.omegabook.common.dto.auth.AccessDto;
import com.omegabook.common.enums.Permission;

/**
 * Gộp vai trò, phân công và quyền lẻ thành quyền thực tế (docs/phan-quyen.md, mục 2). Hàm thuần, không đụng CSDL.
 */
public final class AccessCalculator {

	private AccessCalculator() {
	}

	/** Một phân công: quyền của vai trò, tại cửa hàng ({@code storeId}) hoặc toàn chuỗi ({@code null}). */
	public record RoleGrant(Set<Permission> permissions, String storeId, boolean admin) {
	}

	/** Một quyền lẻ: cộng ({@code grant}) hoặc trừ. */
	public record Adjustment(Permission permission, String storeId, boolean grant) {
	}

	public static AccessDto compute(String homeStoreId, Collection<String> allStores, List<RoleGrant> roles,
			List<Adjustment> adjustments) {
		// Quản trị chỉ có hiệu lực khi phân công toàn chuỗi; khi đó quyền lẻ không áp dụng.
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
			// Trừ luôn thắng cộng.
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

	/**
	 * {@code holder} có mọi quyền mà {@code other} có, ở mọi cửa hàng (dùng để chặn quản lý người có quyền vượt mình).
	 */
	public static boolean covers(AccessDto holder, AccessDto other, Collection<String> allStores) {
		if (holder.admin()) {
			return true;
		}
		if (other.admin() || !holder.chain().containsAll(other.chain())) {
			return false;
		}
		for (String store : allStores) {
			if (!holder.stores().getOrDefault(store, Set.of()).containsAll(other.stores().getOrDefault(store, Set.of()))) {
				return false;
			}
		}
		return true;
	}

	/** Có một quyền ở mọi cửa hàng (để giao ở phạm vi toàn chuỗi). */
	public static boolean holdsEverywhere(AccessDto access, Permission permission, Collection<String> allStores) {
		if (access.admin()) {
			return true;
		}
		if (!permission.storeScoped()) {
			return access.chain().contains(permission);
		}
		return allStores.stream().allMatch(store -> access.stores().getOrDefault(store, Set.of()).contains(permission));
	}

	/** Có một quyền tại một cửa hàng, không xét giới hạn "tại cửa hàng gốc" (để giao quyền tại cửa hàng đó). */
	public static boolean holdsAt(AccessDto access, Permission permission, String storeId) {
		if (access.admin()) {
			return true;
		}
		if (!permission.storeScoped()) {
			return access.chain().contains(permission);
		}
		return access.stores().getOrDefault(storeId, Set.of()).contains(permission);
	}
}
