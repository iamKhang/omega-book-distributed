package com.omegabook.fx.screens.inventory;

import java.util.Set;

import com.omegabook.client.session.ClientContext;
import com.omegabook.common.enums.Permission;

/**
 * Cửa hàng theo quyền của người đăng nhập: cửa hàng gốc (nơi lập, nhận, đếm chứng từ), cửa hàng xem được (lọc theo
 * cửa hàng khi xem được ở hơn một nơi).
 */
public final class Stores {

	private Stores() {
	}

	/** Cửa hàng gốc của nhân viên đang đăng nhập. */
	public static String home() {
		return ClientContext.isLoggedIn() ? ClientContext.homeStoreId() : null;
	}

	/** Tên cửa hàng gốc. */
	public static String homeName() {
		return ClientContext.isLoggedIn() && ClientContext.employee() != null
				? ClientContext.employee().storeName()
				: null;
	}

	public static boolean isHome(String storeId) {
		return storeId != null && storeId.equals(home());
	}

	/** Xem được ở hơn một cửa hàng: có bộ lọc cửa hàng. */
	public static boolean canChoose(Permission view) {
		return ClientContext.storesWith(view).size() > 1;
	}

	public static boolean canAt(Permission permission, String storeId) {
		return ClientContext.canAt(permission, storeId);
	}

	/** Cửa hàng xem mặc định: cửa hàng gốc nếu có quyền xem ở đó, không thì cửa hàng đầu tiên có quyền. */
	public static String defaultStore(Permission view) {
		String home = home();
		Set<String> stores = ClientContext.storesWith(view);
		return home == null || stores.isEmpty() || stores.contains(home) ? home : stores.iterator().next();
	}
}
