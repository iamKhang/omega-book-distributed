package com.omegabook.server.domain;

/** Dòng hàng xuất kho có đơn giá (trả nhà cung cấp, xuất huỷ). */
public interface StockOutDocument {

	interface Line {
		String getProductId();

		Product getProduct();

		com.omegabook.common.enums.StockBucket getBucket();

		int getQuantity();

		double getUnitCost();

		double getLineTotal();
	}
}
