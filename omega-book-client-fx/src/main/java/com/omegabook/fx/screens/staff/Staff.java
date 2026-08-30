package com.omegabook.fx.screens.staff;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import com.omegabook.client.session.ClientContext;
import com.omegabook.common.dto.inventory.StoreDto;
import com.omegabook.common.enums.Permission;
import com.omegabook.fx.view.Choice;

/** Người đang đăng nhập và cửa hàng theo quyền, dùng chung cho các màn hình Nhân viên và Quỹ tiền mặt. */
public final class Staff {

	private Staff() {
	}

	/** {@code employeeId} là người đang đăng nhập. */
	public static boolean isMe(String employeeId) {
		return employeeId != null && ClientContext.isLoggedIn() && ClientContext.employee() != null
				&& employeeId.equals(ClientContext.employee().employeeId());
	}

	public static String home() {
		return ClientContext.isLoggedIn() ? ClientContext.homeStoreId() : null;
	}

	/** Xem được ở hơn một cửa hàng: có bộ lọc cửa hàng. */
	public static boolean canChoose(Permission view) {
		return ClientContext.isLoggedIn() && ClientContext.storesWith(view).size() > 1;
	}

	/** Cửa hàng xem mặc định: cửa hàng gốc nếu có quyền xem ở đó, không thì cửa hàng đầu tiên có quyền. */
	public static String defaultStore(Permission view) {
		String home = home();
		Set<String> stores = ClientContext.isLoggedIn() ? ClientContext.storesWith(view) : Set.of();
		return home == null || stores.isEmpty() || stores.contains(home) ? home : stores.iterator().next();
	}

	/** Lựa chọn cửa hàng cho chip lọc: "Tất cả cửa hàng" rồi các cửa hàng có một trong các quyền. */
	public static List<Choice<String>> storeChoices(List<StoreDto> stores, String allLabel, Permission... anyOf) {
		List<Choice<String>> choices = new ArrayList<>();
		if (allLabel != null) {
			choices.add(Choice.all(allLabel));
		}
		for (StoreDto store : stores) {
			for (Permission permission : anyOf) {
				if (ClientContext.canAt(permission, store.storeId())) {
					choices.add(new Choice<>(store.name(), store.storeId()));
					break;
				}
			}
		}
		return choices;
	}

	/**
	 * Cửa hàng chọn được cho chứng từ, chương trình, hồ sơ mới: bỏ cửa hàng đã ngừng hoạt động, trừ cửa hàng trong
	 * {@code keep} (đã gắn sẵn với thứ đang sửa, để vẫn hiện và giữ nguyên được).
	 */
	public static List<StoreDto> operating(List<StoreDto> stores, java.util.Collection<String> keep) {
		return stores.stream().filter(s -> s.operating() || keep != null && keep.contains(s.storeId())).toList();
	}

	/** Mã các cửa hàng (để tính quyền "ở mọi cửa hàng"). */
	public static List<String> ids(List<StoreDto> stores) {
		return stores.stream().map(StoreDto::storeId).toList();
	}
}
