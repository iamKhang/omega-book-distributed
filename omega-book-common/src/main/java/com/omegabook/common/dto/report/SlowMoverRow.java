package com.omegabook.common.dto.report;

import java.time.LocalDateTime;

import com.omegabook.common.enums.ProductKind;

/**
 * Sản phẩm còn tồn mà lâu không bán ở một cửa hàng.
 *
 * @param lastSoldAt     lần bán gần nhất tại cửa hàng ({@code null}: chưa bán lần nào)
 * @param lastReceivedAt lần nhập hàng, nhận chuyển kho gần nhất tại cửa hàng ({@code null}: không có trên thẻ kho,
 *                       gồm cả tồn chép từ hệ thống cũ khi nâng cấp)
 * @param stockValue     giá trị tồn theo giá vốn hiện tại ({@code null} khi không có quyền xem lợi nhuận)
 */
public record SlowMoverRow(String storeId, String storeName, String productId, String name, ProductKind kind,
		int onHand, LocalDateTime lastSoldAt, LocalDateTime lastReceivedAt, Double stockValue) {
}
