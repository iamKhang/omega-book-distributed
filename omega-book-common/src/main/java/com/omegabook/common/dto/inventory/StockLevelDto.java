package com.omegabook.common.dto.inventory;

import com.omegabook.common.enums.ProductKind;

/**
 * Tồn của một sản phẩm tại một cửa hàng.
 *
 * @param onHand      tồn bán được
 * @param damaged     tồn hàng lỗi (chờ trả nhà cung cấp hoặc xuất huỷ)
 * @param minQuantity tồn tối thiểu, 0 = không theo dõi
 * @param onOrder     số đang đặt nhà cung cấp mà chưa về (đơn Đã đặt/Đang nhận của cửa hàng này)
 * @param costPrice   giá vốn bình quân hiện tại
 * @param low         tồn bán được + đang đặt vẫn không vượt tồn tối thiểu
 */
public record StockLevelDto(String storeId, String productId, String productName, ProductKind kind, double price,
		double costPrice, int onHand, int damaged, int minQuantity, int onOrder, boolean low) {
}
