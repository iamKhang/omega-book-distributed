package com.omegabook.common.dto.inventory;



/** Một dòng chuyển kho; {@code receivedQuantity} là {@code null} khi chưa nhận. */
public record TransferLineDto(String productId, String productName, int quantity, Integer receivedQuantity,
		String note) {
}
