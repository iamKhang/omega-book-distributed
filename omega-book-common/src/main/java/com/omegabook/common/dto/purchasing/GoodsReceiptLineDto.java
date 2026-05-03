package com.omegabook.common.dto.purchasing;



/** Một dòng phiếu nhập kho. */
public record GoodsReceiptLineDto(String productId, String productName, int acceptedQuantity,
		int rejectedQuantity, double unitCost, double lineTotal, String note) {
}
