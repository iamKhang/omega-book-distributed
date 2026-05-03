package com.omegabook.common.dto.inventory;



/** Tồn của một sản phẩm ở một cửa hàng (xem trên màn hình sản phẩm). */
public record ProductStockDto(String storeId, String storeName, int onHand, int damaged, int minQuantity) {
}
