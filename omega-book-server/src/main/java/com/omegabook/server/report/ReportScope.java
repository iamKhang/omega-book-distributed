package com.omegabook.server.report;

import java.util.Set;

/**
 * Cửa hàng của một báo cáo, đã kiểm tra quyền.
 *
 * @param storeId       cửa hàng được chọn ({@code null}: mọi cửa hàng được xem)
 * @param storeName     tên để hiển thị
 * @param stores        các cửa hàng được tính; {@code null} = mọi cửa hàng, kể cả hoá đơn cũ không rõ cửa hàng
 * @param profitVisible có quyền xem giá vốn, lợi nhuận ở mọi cửa hàng được tính
 */
record ReportScope(String storeId, String storeName, Set<String> stores, boolean profitVisible) {

	boolean allStores() {
		return stores == null;
	}

	boolean includes(String store) {
		return stores == null || store != null && stores.contains(store);
	}
}
