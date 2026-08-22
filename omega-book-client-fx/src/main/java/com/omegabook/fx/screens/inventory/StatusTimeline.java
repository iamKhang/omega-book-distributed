package com.omegabook.fx.screens.inventory;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import org.kordamp.ikonli.Ikon;
import org.kordamp.ikonli.material2.Material2OutlinedAL;
import org.kordamp.ikonli.material2.Material2OutlinedMZ;

import com.omegabook.client.format.Formats;
import com.omegabook.common.dto.inventory.StocktakeDto;
import com.omegabook.common.dto.inventory.TransferDto;
import com.omegabook.common.dto.purchasing.PurchaseOrderDto;
import com.omegabook.common.enums.PurchaseOrderStatus;
import com.omegabook.common.enums.StocktakeStatus;
import com.omegabook.common.enums.TransferStatus;
import com.omegabook.fx.ui.Icons;
import com.omegabook.fx.ui.Ui;

import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

/**
 * Dòng trạng thái của một chứng từ: các bước đã qua (dấu tích, kèm thời điểm), bước hiện tại (tô màu nhấn), bước
 * chưa tới (mờ); kết thúc bằng huỷ (đỏ) hoặc đóng (xám). Ví dụ đơn đặt hàng: Nháp → Đã đặt → Nhận một phần → Hoàn tất.
 */
public final class StatusTimeline extends HBox {

	/** Trạng thái một bước. */
	public enum State {
		DONE, ACTIVE, PENDING, STOPPED, CLOSED
	}

	/** Một bước: tên, thời điểm (có thể {@code null}), trạng thái. */
	public record Step(String label, LocalDateTime at, State state) {
	}

	private final List<Step> steps;

	public StatusTimeline(List<Step> steps) {
		this.steps = List.copyOf(steps);
		getStyleClass().add("ob-timeline");
		setId("status-timeline");
		for (int i = 0; i < this.steps.size(); i++) {
			Step step = this.steps.get(i);
			if (i > 0) {
				Region line = new Region();
				line.getStyleClass().add("ob-timeline-line");
				if (step.state() != State.PENDING) {
					line.getStyleClass().add("done");
				}
				HBox.setHgrow(line, Priority.ALWAYS);
				getChildren().add(line);
			}
			getChildren().add(stepNode(step, i + 1));
		}
	}

	public List<Step> steps() {
		return steps;
	}

	private static VBox stepNode(Step step, int index) {
		Label dot = new Label();
		dot.getStyleClass().add("ob-timeline-dot");
		Ikon icon = switch (step.state()) {
		case DONE -> Material2OutlinedAL.CHECK;
		case ACTIVE -> Material2OutlinedMZ.RADIO_BUTTON_CHECKED;
		case STOPPED -> Material2OutlinedAL.CLOSE;
		case CLOSED -> Material2OutlinedAL.BLOCK;
		case PENDING -> null;
		};
		if (icon == null) {
			dot.setText(Integer.toString(index));
		} else {
			dot.setGraphic(Icons.of(icon, 14));
		}
		Label label = Ui.label(step.label(), "ob-timeline-label");
		label.setWrapText(true);
		label.setMaxWidth(110);
		VBox box = new VBox(dot, label);
		if (step.at() != null) {
			box.getChildren().add(Ui.label(Formats.dateTime(step.at()), "ob-timeline-date"));
		}
		box.getStyleClass().addAll("ob-timeline-step", step.state().name().toLowerCase(java.util.Locale.ROOT));
		return box;
	}

	// ---------------------------------------------------------------- các bước theo loại chứng từ

	/** Nháp → Đã đặt → Nhận một phần → Hoàn tất; hoặc dừng ở Đã huỷ / Đã đóng. */
	public static List<Step> purchaseOrder(PurchaseOrderDto order) {
		PurchaseOrderStatus status = order.status();
		List<Step> steps = new ArrayList<>();
		switch (status) {
		case DRAFT -> {
			steps.add(new Step("Nháp", order.createdAt(), State.ACTIVE));
			steps.add(new Step("Đã đặt", null, State.PENDING));
			steps.add(new Step("Nhận một phần", null, State.PENDING));
			steps.add(new Step("Hoàn tất", null, State.PENDING));
		}
		case ORDERED -> {
			steps.add(new Step("Nháp", order.createdAt(), State.DONE));
			steps.add(new Step("Đã đặt", order.orderedAt(), State.ACTIVE));
			steps.add(new Step("Nhận một phần", null, State.PENDING));
			steps.add(new Step("Hoàn tất", null, State.PENDING));
		}
		case RECEIVING -> {
			steps.add(new Step("Nháp", order.createdAt(), State.DONE));
			steps.add(new Step("Đã đặt", order.orderedAt(), State.DONE));
			steps.add(new Step("Nhận một phần", order.lastReceivedAt(), State.ACTIVE));
			steps.add(new Step("Hoàn tất", null, State.PENDING));
		}
		case COMPLETED -> {
			steps.add(new Step("Nháp", order.createdAt(), State.DONE));
			steps.add(new Step("Đã đặt", order.orderedAt(), State.DONE));
			steps.add(new Step("Nhận hàng", order.lastReceivedAt(), State.DONE));
			steps.add(new Step("Hoàn tất", order.closedAt() != null ? order.closedAt() : order.lastReceivedAt(),
					State.DONE));
		}
		case CANCELLED -> {
			steps.add(new Step("Nháp", order.createdAt(), State.DONE));
			if (order.orderedAt() != null) {
				steps.add(new Step("Đã đặt", order.orderedAt(), State.DONE));
			}
			steps.add(new Step("Đã huỷ", order.closedAt(), State.STOPPED));
		}
		case CLOSED -> {
			steps.add(new Step("Nháp", order.createdAt(), State.DONE));
			steps.add(new Step("Đã đặt", order.orderedAt(), State.DONE));
			steps.add(new Step("Nhận một phần", order.lastReceivedAt(), State.DONE));
			steps.add(new Step("Đã đóng", order.closedAt(), State.CLOSED));
		}
		}
		return steps;
	}

	/** Xuất kho → Đang chuyển → Đã nhận; hoặc Đã huỷ (hàng về lại cửa hàng chuyển). */
	public static List<Step> transfer(TransferDto transfer) {
		TransferStatus status = transfer.status();
		List<Step> steps = new ArrayList<>();
		steps.add(new Step("Xuất kho", transfer.createdAt(), State.DONE));
		switch (status) {
		case IN_TRANSIT -> {
			steps.add(new Step("Đang chuyển", null, State.ACTIVE));
			steps.add(new Step("Đã nhận", null, State.PENDING));
		}
		case RECEIVED -> {
			steps.add(new Step("Đang chuyển", null, State.DONE));
			steps.add(new Step("Đã nhận", transfer.closedAt(), State.DONE));
		}
		case CANCELLED -> steps.add(new Step("Đã huỷ", transfer.closedAt(), State.STOPPED));
		}
		return steps;
	}

	/** Mở phiếu → Đang đếm → Đã cân bằng; hoặc Đã huỷ. */
	public static List<Step> stocktake(StocktakeDto stocktake) {
		StocktakeStatus status = stocktake.status();
		List<Step> steps = new ArrayList<>();
		steps.add(new Step("Mở phiếu", stocktake.createdAt(), State.DONE));
		switch (status) {
		case OPEN -> {
			steps.add(new Step("Đang đếm", null, State.ACTIVE));
			steps.add(new Step("Cân bằng kho", null, State.PENDING));
		}
		case BALANCED -> {
			steps.add(new Step("Đếm xong", null, State.DONE));
			steps.add(new Step("Đã cân bằng", stocktake.closedAt(), State.DONE));
		}
		case CANCELLED -> steps.add(new Step("Đã huỷ", stocktake.closedAt(), State.STOPPED));
		}
		return steps;
	}
}
