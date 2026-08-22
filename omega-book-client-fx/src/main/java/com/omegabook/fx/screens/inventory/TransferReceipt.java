package com.omegabook.fx.screens.inventory;

import java.util.ArrayList;
import java.util.List;

import com.omegabook.common.dto.inventory.ReceiveLineRequest;
import com.omegabook.common.dto.inventory.ReceiveTransferRequest;
import com.omegabook.common.dto.inventory.TransferDto;
import com.omegabook.common.dto.inventory.TransferLineDto;

import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;

/**
 * Số thực nhận của phiếu chuyển kho (như {@code StockTransfer_GUI} của Swing): mặc định bằng số chuyển; nhận thiếu
 * phải ghi chú; không nhận quá số chuyển. Không phụ thuộc giao diện (chỉ dùng thuộc tính JavaFX), kiểm thử được.
 */
final class TransferReceipt {

	static final class Line {
		final TransferLineDto line;
		final ObjectProperty<Integer> received = new SimpleObjectProperty<>();
		final StringProperty note = new SimpleStringProperty("");

		Line(TransferLineDto line) {
			this.line = line;
			received.set(line.quantity());
		}

		TransferLineDto line() {
			return line;
		}

		/** Số thiếu (0 nếu đủ hoặc chưa nhập). */
		int shortage() {
			Integer value = received.get();
			return value == null ? 0 : Math.max(0, line.quantity() - value);
		}
	}

	record Problem(int index, String message) {
	}

	private final List<Line> lines = new ArrayList<>();

	TransferReceipt(TransferDto transfer) {
		transfer.lines().forEach(line -> lines.add(new Line(line)));
	}

	List<Line> lines() {
		return lines;
	}

	int sent() {
		return lines.stream().mapToInt(l -> l.line.quantity()).sum();
	}

	int received() {
		return lines.stream().mapToInt(l -> l.received.get() == null ? 0 : l.received.get()).sum();
	}

	int shortage() {
		return lines.stream().mapToInt(Line::shortage).sum();
	}

	Problem validate() {
		for (int i = 0; i < lines.size(); i++) {
			Line line = lines.get(i);
			int sent = line.line.quantity();
			Integer received = line.received.get();
			String productId = line.line.productId();
			if (received == null || received < 0 || received > sent) {
				return new Problem(i, "Số thực nhận của " + productId + " phải từ 0 đến " + sent);
			}
			if (received < sent && StockRequests.textOrNull(line.note.get()) == null) {
				return new Problem(i, productId + " nhận thiếu " + (sent - received) + ", cần ghi chú lí do");
			}
		}
		return null;
	}

	ReceiveTransferRequest request(String note) {
		List<ReceiveLineRequest> requests = new ArrayList<>();
		for (Line line : lines) {
			requests.add(new ReceiveLineRequest(line.line.productId(), line.received.get(),
					StockRequests.textOrNull(line.note.get())));
		}
		return new ReceiveTransferRequest(StockRequests.textOrNull(note), requests);
	}
}
