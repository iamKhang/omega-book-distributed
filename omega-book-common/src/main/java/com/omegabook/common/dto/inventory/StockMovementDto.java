package com.omegabook.common.dto.inventory;

import com.omegabook.common.enums.MovementType;
import com.omegabook.common.enums.StockBucket;
import java.time.LocalDateTime;

/**
 * Một dòng thẻ kho.
 *
 * @param quantity     số lượng thay đổi (dương: nhập, âm: xuất)
 * @param balanceAfter tồn của loại tồn {@code bucket} tại cửa hàng ngay sau biến động
 * @param unitCost     giá vốn tại thời điểm biến động
 * @param referenceId  mã chứng từ gốc (hoá đơn, phiếu nhập, ...)
 */
public record StockMovementDto(long id, LocalDateTime createdAt, String storeId, String productId,
		String productName, MovementType type, StockBucket bucket, int quantity, int balanceAfter, double unitCost,
		String referenceId, String employeeName, String note) {
}
