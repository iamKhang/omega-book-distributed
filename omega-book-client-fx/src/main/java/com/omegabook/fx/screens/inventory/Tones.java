package com.omegabook.fx.screens.inventory;

import com.omegabook.common.enums.MovementType;
import com.omegabook.common.enums.PurchaseOrderStatus;
import com.omegabook.common.enums.StocktakeStatus;
import com.omegabook.common.enums.TransferStatus;
import com.omegabook.fx.ui.Tone;

/** Màu nhãn trạng thái của các chứng từ nhập hàng và kho (một chỗ để mọi màn hình dùng cùng màu). */
public final class Tones {

	private Tones() {
	}

	public static Tone order(PurchaseOrderStatus status) {
		if (status == null) {
			return Tone.NEUTRAL;
		}
		return switch (status) {
		case DRAFT -> Tone.NEUTRAL;
		case ORDERED -> Tone.INFO;
		case RECEIVING -> Tone.WARNING;
		case COMPLETED -> Tone.SUCCESS;
		case CLOSED -> Tone.ACCENT;
		case CANCELLED -> Tone.DANGER;
		};
	}

	public static Tone transfer(TransferStatus status) {
		if (status == null) {
			return Tone.NEUTRAL;
		}
		return switch (status) {
		case IN_TRANSIT -> Tone.WARNING;
		case RECEIVED -> Tone.SUCCESS;
		case CANCELLED -> Tone.DANGER;
		};
	}

	public static Tone stocktake(StocktakeStatus status) {
		if (status == null) {
			return Tone.NEUTRAL;
		}
		return switch (status) {
		case OPEN -> Tone.WARNING;
		case BALANCED -> Tone.SUCCESS;
		case CANCELLED -> Tone.DANGER;
		};
	}

	/** Nghiệp vụ thẻ kho: nhập (xanh), xuất (đỏ), điều chỉnh (thông tin). */
	public static Tone movement(MovementType type) {
		if (type == null) {
			return Tone.NEUTRAL;
		}
		return switch (type) {
		case OPENING -> Tone.NEUTRAL;
		case PURCHASE_RECEIPT, CUSTOMER_RETURN, TRANSFER_IN, TRANSFER_CANCEL -> Tone.SUCCESS;
		case SALE, EXCHANGE_OUT, SUPPLIER_RETURN, TRANSFER_OUT, WRITE_OFF -> Tone.DANGER;
		case STOCKTAKE -> Tone.INFO;
		};
	}
}
