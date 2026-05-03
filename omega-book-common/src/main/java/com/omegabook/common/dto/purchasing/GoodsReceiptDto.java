package com.omegabook.common.dto.purchasing;

import java.time.LocalDateTime;
import java.util.List;

/** Phiếu nhập kho; {@code lines} rỗng trong danh sách. */
public record GoodsReceiptDto(String receiptId, String purchaseOrderId, String supplierId, String supplierName,
		String storeId, String storeName, LocalDateTime receivedAt, String employeeName, String supplierDocument,
		String note, double total, int rejectedQuantity, List<GoodsReceiptLineDto> lines) {
}
