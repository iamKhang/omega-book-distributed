package com.omegabook.common.dto.report;

/** Số liệu của một cửa hàng; {@code storeId == null} là hoá đơn cũ không rõ cửa hàng. */
public record StoreSales(String storeId, String storeName, SalesFigures figures) {
}
