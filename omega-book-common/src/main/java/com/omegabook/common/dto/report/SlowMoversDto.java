package com.omegabook.common.dto.report;

import java.time.LocalDate;
import java.util.List;

/**
 * Hàng chậm bán: còn tồn, không bán từ {@code since}, và không nhập thêm từ ngày đó (hàng mới nhập chưa tính).
 *
 * @param days          số ngày không bán
 * @param since         mốc ngày: hôm nay − {@code days}
 * @param profitVisible có quyền xem giá vốn ở mọi cửa hàng trong phạm vi
 */
public record SlowMoversDto(String storeId, String storeName, int days, LocalDate since, boolean profitVisible,
		List<SlowMoverRow> rows) {
}
