package com.omegabook.common.dto.auth;

import java.util.EnumSet;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

import com.omegabook.common.enums.Permission;
import com.omegabook.common.enums.PermissionScope;

/**
 * Quyền thực tế của một nhân viên, đã gộp vai trò, phân công và quyền lẻ. Server dùng để kiểm tra, client dùng để ẩn
 * hiện menu và nút bấm: cả hai cùng một cách hiểu nhờ các hàm dưới đây.
 *
 * @param admin       giữ vai trò Quản trị hệ thống
 * @param homeStoreId cửa hàng gốc trong hồ sơ nhân viên (có thể {@code null})
 * @param chain       các quyền phạm vi toàn chuỗi đang có
 * @param stores      các quyền gắn với cửa hàng, theo từng cửa hàng (chỉ liệt kê cửa hàng có ít nhất một quyền)
 */
public record AccessDto(boolean admin, String homeStoreId, Set<Permission> chain,
		Map<String, Set<Permission>> stores) {

	public AccessDto {
		chain = chain == null || chain.isEmpty() ? Set.of() : Set.copyOf(chain);
		Map<String, Set<Permission>> copy = new TreeMap<>();
		if (stores != null) {
			stores.forEach((store, permissions) -> {
				if (store != null && permissions != null && !permissions.isEmpty()) {
					copy.put(store, Set.copyOf(permissions));
				}
			});
		}
		stores = Map.copyOf(copy);
	}

	/** Không có quyền gì (chưa đăng nhập). */
	public static AccessDto none() {
		return new AccessDto(false, null, Set.of(), Map.of());
	}

	/** Có quyền ở cửa hàng gốc (với quyền gắn cửa hàng) hoặc ở toàn chuỗi. */
	public boolean can(Permission permission) {
		return permission.scope() == PermissionScope.CHAIN ? chain.contains(permission)
				: canAt(permission, homeStoreId);
	}

	/** Có quyền tại một cửa hàng. Quyền "tại cửa hàng gốc" chỉ đúng khi đó là cửa hàng gốc. */
	public boolean canAt(Permission permission, String storeId) {
		if (permission.scope() == PermissionScope.CHAIN) {
			return chain.contains(permission);
		}
		if (storeId == null || permission.scope() == PermissionScope.HOME && !storeId.equals(homeStoreId)) {
			return false;
		}
		return stores.getOrDefault(storeId, Set.of()).contains(permission);
	}

	/** Có quyền ở ít nhất một nơi dùng được (để mở màn hình). */
	public boolean canAnywhere(Permission permission) {
		return switch (permission.scope()) {
		case CHAIN -> chain.contains(permission);
		case HOME -> canAt(permission, homeStoreId);
		case STORE -> stores.values().stream().anyMatch(set -> set.contains(permission));
		};
	}

	/** Các cửa hàng có một quyền gắn cửa hàng, theo thứ tự mã. */
	public Set<String> storesWith(Permission permission) {
		Set<String> result = new TreeSet<>();
		stores.forEach((store, permissions) -> {
			if (canAt(permission, store)) {
				result.add(store);
			}
		});
		return result;
	}

	/** Mọi quyền có ở một cửa hàng, kể cả quyền toàn chuỗi. */
	public Set<Permission> permissionsAt(String storeId) {
		Set<Permission> result = EnumSet.noneOf(Permission.class);
		result.addAll(chain);
		for (Permission permission : stores.getOrDefault(storeId, Set.of())) {
			if (canAt(permission, storeId)) {
				result.add(permission);
			}
		}
		return result;
	}
}
