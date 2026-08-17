package com.omegabook.client.session;

import java.util.prefs.Preferences;

/**
 * Quầy thu ngân của máy này, nhớ theo từng cửa hàng (máy chọn quầy một lần lúc mở ca đầu tiên). Lưu trong
 * {@link Preferences} của người dùng hệ điều hành, không gửi lên server.
 */
public final class RegisterPreference {

	private static final String NODE = "omega-book-client/registers";

	private RegisterPreference() {
	}

	/** Quầy đã chọn cho cửa hàng, {@code null} nếu chưa chọn. */
	public static String get(String storeId) {
		if (storeId == null) {
			return null;
		}
		try {
			return Preferences.userRoot().node(NODE).get(storeId, null);
		} catch (RuntimeException e) {
			return null;
		}
	}

	public static void set(String storeId, String registerId) {
		if (storeId == null) {
			return;
		}
		try {
			Preferences node = Preferences.userRoot().node(NODE);
			if (registerId == null) {
				node.remove(storeId);
			} else {
				node.put(storeId, registerId);
			}
		} catch (RuntimeException e) {
			// Không ghi được (quyền hệ điều hành): lần sau chọn lại quầy.
		}
	}

	/** Quầy của máy này ở cửa hàng gốc của nhân viên đang đăng nhập. */
	public static String current() {
		return get(ClientContext.homeStoreId());
	}
}
