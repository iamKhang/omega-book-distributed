package com.omegabook.fx.screens.purchasing;

import java.util.ArrayList;
import java.util.List;

import com.omegabook.client.format.Formats;
import com.omegabook.common.dto.catalog.SupplierDto;
import com.omegabook.common.dto.purchasing.PurchaseOrderDto;
import com.omegabook.common.dto.purchasing.PurchaseOrderLineDto;
import com.omegabook.common.dto.purchasing.PurchaseOrderLineRequest;
import com.omegabook.common.dto.purchasing.PurchaseOrderRequest;
import com.omegabook.common.dto.purchasing.ReorderSuggestionDto;
import com.omegabook.common.enums.ProductKind;
import com.omegabook.fx.view.LineEditor;

/**
 * Giá nhập của đơn đặt hàng (như {@code PurchaseOrderEditor} của Swing): sách theo chiết khấu mặc định của nhà cung
 * cấp trên giá bìa, văn phòng phẩm (hoặc NCC không có chiết khấu) theo giá vốn hiện tại; người lập sửa được từng dòng.
 * Không phụ thuộc giao diện, kiểm thử được.
 */
final class PurchaseCosts {

	private PurchaseCosts() {
	}

	/** Giá mặc định cho dòng vừa thêm. */
	static void applyDefault(LineEditor.Row row, SupplierDto supplier) {
		if (row.kind() == ProductKind.BOOK && supplier != null && supplier.defaultDiscount() > 0) {
			row.discount(supplier.defaultDiscount());
		} else if (row.costPrice() > 0) {
			row.unitCost(row.costPrice());
		}
	}

	/** Đổi nhà cung cấp: dòng sách đang theo chiết khấu mặc định cũ chuyển sang chiết khấu của NCC mới. */
	static void supplierChanged(List<LineEditor.Row> rows, SupplierDto previous, SupplierDto next) {
		if (previous == null || next == null || previous.defaultDiscount() <= 0 || next.defaultDiscount() <= 0) {
			return;
		}
		for (LineEditor.Row row : rows) {
			if (row.kind() == ProductKind.BOOK && row.discount() != null
					&& row.discount() == previous.defaultDiscount()) {
				row.discount(next.defaultDiscount());
			}
		}
	}

	/** "Chiết khấu sách 30%, nợ 45 ngày". */
	static String terms(SupplierDto supplier) {
		if (supplier == null) {
			return "";
		}
		String discount = supplier.defaultDiscount() > 0
				? "Chiết khấu sách " + Formats.decimal(supplier.defaultDiscount(), 2) + "%"
				: "Không có chiết khấu mặc định";
		return discount + " · nợ " + supplier.paymentTermDays() + " ngày";
	}

	/** Tổng tiền dự kiến (server tính lại khi lưu). */
	static double total(List<LineEditor.Row> rows) {
		double sum = 0;
		for (LineEditor.Row row : rows) {
			Double cost = row.effectiveCost();
			sum += cost == null ? 0 : cost * row.quantity();
		}
		return sum;
	}

	static int quantity(List<LineEditor.Row> rows) {
		return rows.stream().mapToInt(LineEditor.Row::quantity).sum();
	}

	/** Dòng của đơn nháp đang sửa. */
	static List<LineEditor.Row> rowsOf(PurchaseOrderDto order) {
		List<LineEditor.Row> rows = new ArrayList<>();
		for (PurchaseOrderLineDto line : order.lines()) {
			LineEditor.Row row = new LineEditor.Row(line.productId(), line.productName(), line.kind(), line.price(),
					line.quantity());
			if (line.discountPercent() != null) {
				row.discount(line.discountPercent());
			} else {
				row.unitCost(line.unitCost());
			}
			rows.add(row);
		}
		return rows;
	}

	static LineEditor.Row rowOf(ReorderSuggestionDto suggestion) {
		return new LineEditor.Row(suggestion.productId(), suggestion.productName(), suggestion.kind(),
				suggestion.price(), suggestion.suggestedQuantity()).costPrice(suggestion.costPrice());
	}

	static PurchaseOrderRequest request(String supplierId, String note, List<LineEditor.Row> rows) {
		List<PurchaseOrderLineRequest> lines = new ArrayList<>();
		for (LineEditor.Row row : rows) {
			lines.add(new PurchaseOrderLineRequest(row.productId(), row.quantity(), row.unitCost(), row.discount()));
		}
		String text = note == null || note.isBlank() ? null : note.trim();
		return new PurchaseOrderRequest(supplierId, text, lines);
	}
}
