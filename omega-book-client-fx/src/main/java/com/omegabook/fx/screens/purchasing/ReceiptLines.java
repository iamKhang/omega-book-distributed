package com.omegabook.fx.screens.purchasing;

import java.util.ArrayList;
import java.util.List;

import com.omegabook.common.dto.purchasing.GoodsReceiptRequest;
import com.omegabook.common.dto.purchasing.PurchaseOrderDto;
import com.omegabook.common.dto.purchasing.PurchaseOrderLineDto;
import com.omegabook.common.dto.purchasing.ReceiptLineRequest;

import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;

/**
 * Số nhận của một lần nhận hàng theo đơn (như {@code ReceiveGoodsDialog} của Swing): mỗi dòng còn hàng chưa giao có số
 * nhận đạt (mặc định = số còn lại, vào kho bán được), số hỏng/thiếu (không nhập kho, bắt buộc ghi chú) và ghi chú.
 * Không phụ thuộc giao diện (chỉ dùng thuộc tính JavaFX), kiểm thử được.
 */
final class ReceiptLines {

	/** Một dòng đang nhận. */
	static final class Line {
		final PurchaseOrderLineDto order;
		final ObjectProperty<Integer> accepted = new SimpleObjectProperty<>();
		final ObjectProperty<Integer> rejected = new SimpleObjectProperty<>(0);
		final StringProperty note = new SimpleStringProperty("");

		Line(PurchaseOrderLineDto order) {
			this.order = order;
			accepted.set(order.remainingQuantity());
		}

		PurchaseOrderLineDto order() {
			return order;
		}

		int acceptedValue() {
			return accepted.get() == null ? 0 : accepted.get();
		}

		int rejectedValue() {
			return rejected.get() == null ? 0 : rejected.get();
		}

		/** Còn lại sau lần nhận này. */
		int leftAfter() {
			return Math.max(0, order.remainingQuantity() - acceptedValue());
		}
	}

	/** Lỗi ở một dòng. */
	record Problem(int index, String message) {
	}

	private final PurchaseOrderDto order;
	private final List<Line> lines = new ArrayList<>();

	ReceiptLines(PurchaseOrderDto order) {
		this.order = order;
		for (PurchaseOrderLineDto line : order.lines()) {
			if (line.remainingQuantity() > 0) {
				lines.add(new Line(line));
			}
		}
	}

	List<Line> lines() {
		return lines;
	}

	boolean isEmpty() {
		return lines.isEmpty();
	}

	/** "Nhận đủ tất cả" ({@code true}) hoặc "Xoá số nhận". */
	void fill(boolean all) {
		for (Line line : lines) {
			line.accepted.set(all ? line.order.remainingQuantity() : 0);
		}
	}

	int acceptedQuantity() {
		return lines.stream().mapToInt(Line::acceptedValue).sum();
	}

	int rejectedQuantity() {
		return lines.stream().mapToInt(Line::rejectedValue).sum();
	}

	double acceptedValue() {
		return lines.stream().mapToDouble(line -> line.acceptedValue() * line.order.unitCost()).sum();
	}

	/** Lỗi đầu tiên (câu chữ như bản Swing), {@code null} nếu gửi được. */
	Problem validate() {
		int acceptedTotal = 0;
		for (int i = 0; i < lines.size(); i++) {
			Line line = lines.get(i);
			int accepted = line.acceptedValue();
			int rejected = line.rejectedValue();
			String productId = line.order.productId();
			if (accepted < 0 || rejected < 0) {
				return new Problem(i, "Số lượng của " + productId + " không được âm");
			}
			if (accepted > line.order.remainingQuantity()) {
				return new Problem(i, productId + " chỉ còn " + line.order.remainingQuantity()
						+ " cái chưa giao, không nhận quá số đã đặt (hàng giao thừa cần lập đơn bổ sung)");
			}
			if (rejected > 0 && note(line) == null) {
				return new Problem(i, "Ghi chú lí do hỏng/thiếu của " + productId);
			}
			acceptedTotal += accepted;
		}
		if (acceptedTotal == 0) {
			return new Problem(-1, "Chưa nhận được sản phẩm nào; nếu cả lô bị trả lại, không cần lập phiếu nhập");
		}
		return null;
	}

	private static String note(Line line) {
		String note = line.note.get();
		return note == null || note.isBlank() ? null : note.trim();
	}

	/** Yêu cầu gửi server (gọi sau {@link #validate()}); chỉ gồm dòng có số nhận hoặc hỏng. */
	GoodsReceiptRequest request(String supplierDocument, String note) {
		List<ReceiptLineRequest> requests = new ArrayList<>();
		for (Line line : lines) {
			int accepted = line.acceptedValue();
			int rejected = line.rejectedValue();
			if (accepted > 0 || rejected > 0) {
				requests.add(new ReceiptLineRequest(line.order.productId(), accepted, rejected, note(line)));
			}
		}
		return new GoodsReceiptRequest(order.purchaseOrderId(), blank(supplierDocument), blank(note), requests);
	}

	private static String blank(String text) {
		return text == null || text.isBlank() ? null : text.trim();
	}
}
