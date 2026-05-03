package com.omegabook.common.dto.purchasing;

import com.omegabook.common.dto.inventory.StockLineDto;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Phiếu trả hàng nhà cung cấp; {@code lines} rỗng trong danh sách. Đơn giá là giá nhập gần nhất từ chính
 * nhà cung cấp đó (không có thì lấy giá vốn).
 */
public record SupplierReturnDto(String supplierReturnId, String supplierId, String supplierName, String storeId,
		String storeName, LocalDateTime createdAt, String employeeName, String reason, double total,
		List<StockLineDto> lines) {
}
