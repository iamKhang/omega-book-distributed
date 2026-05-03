package com.omegabook.common.dto.purchasing;

import com.omegabook.common.enums.PurchaseOrderStatus;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Đơn đặt hàng nhà cung cấp; {@code lines} và {@code receipts} rỗng trong danh sách.
 *
 * @param total         tổng giá trị đặt
 * @param receivedValue tổng giá trị đã nhận đạt
 */
public record PurchaseOrderDto(String purchaseOrderId, PurchaseOrderStatus status, String supplierId,
		String supplierName, String storeId, String storeName, LocalDateTime createdAt, String createdByName,
		LocalDateTime orderedAt, LocalDateTime lastReceivedAt, LocalDateTime closedAt, String closeReason,
		String note, double total, double receivedValue, List<PurchaseOrderLineDto> lines,
		List<GoodsReceiptDto> receipts) {
}
