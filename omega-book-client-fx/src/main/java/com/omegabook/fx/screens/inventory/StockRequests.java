package com.omegabook.fx.screens.inventory;

import java.util.ArrayList;
import java.util.List;

import com.omegabook.common.dto.inventory.StockLineRequest;
import com.omegabook.fx.view.LineEditor;

/** Dòng hàng gửi server của phiếu trả hàng NCC, chuyển kho, xuất huỷ. Không phụ thuộc giao diện. */
public final class StockRequests {

	private StockRequests() {
	}

	/** @param withBucket gửi kèm loại hàng (trả NCC, xuất huỷ); chuyển kho chỉ chuyển hàng bán được */
	public static List<StockLineRequest> lines(List<LineEditor.Row> rows, boolean withBucket) {
		List<StockLineRequest> requests = new ArrayList<>();
		for (LineEditor.Row row : rows) {
			requests.add(new StockLineRequest(row.productId(), row.quantity(), withBucket ? row.bucket() : null));
		}
		return requests;
	}

	/** Chữ đã bỏ khoảng trắng hai đầu, {@code null} nếu trống. */
	public static String textOrNull(String text) {
		return text == null || text.isBlank() ? null : text.trim();
	}
}
