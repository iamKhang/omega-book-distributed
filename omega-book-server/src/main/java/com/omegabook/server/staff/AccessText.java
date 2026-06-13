package com.omegabook.server.staff;

import java.util.Collection;
import java.util.stream.Collectors;

import com.omegabook.common.enums.Permission;

/** Câu chữ cho nhật ký phân quyền. */
final class AccessText {

	private AccessText() {
	}

	static String permissions(Collection<Permission> permissions) {
		return permissions.stream().sorted().map(Permission::displayName).collect(Collectors.joining(", "));
	}

	static String scope(String storeId) {
		return storeId == null ? "toàn chuỗi" : "cửa hàng " + storeId;
	}
}
