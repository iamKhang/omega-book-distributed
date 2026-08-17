package com.omegabook.client.api;

import java.time.LocalDate;

import com.omegabook.common.enums.MovementType;
import com.omegabook.common.enums.StockBucket;

/** Bộ lọc thẻ kho; trường {@code null} hoặc rỗng là không lọc. */
public record StockMovementQuery(String storeId, String productId, MovementType type, StockBucket bucket,
		String referenceId, LocalDate from, LocalDate to) {

	String appendTo(String path, int page, int size) {
		return new QueryString().add("storeId", storeId).add("productId", productId).add("type", type)
				.add("bucket", bucket).add("referenceId", referenceId).add("from", from).add("to", to)
				.add("page", page).add("size", size).appendTo(path);
	}
}
