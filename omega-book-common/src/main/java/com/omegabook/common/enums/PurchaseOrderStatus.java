package com.omegabook.common.enums;

/** Trạng thái đơn đặt hàng. Mã 0-2 giữ nghĩa của hệ thống cũ (chờ nhận, đã nhận, huỷ). */
public enum PurchaseOrderStatus {
	ORDERED(0, "Đã đặt"),
	COMPLETED(1, "Hoàn tất"),
	CANCELLED(2, "Đã huỷ"),
	DRAFT(3, "Nháp"),
	RECEIVING(4, "Đang nhận"),
	CLOSED(5, "Đã đóng");

	private final int code;
	private final String displayName;

	PurchaseOrderStatus(int code, String displayName) {
		this.code = code;
		this.displayName = displayName;
	}

	/** Giá trị lưu trong CSDL. */
	public int code() {
		return code;
	}

	public String displayName() {
		return displayName;
	}

	/** Còn chờ nhà cung cấp giao hàng (được lập phiếu nhập). */
	public boolean awaitingDelivery() {
		return this == ORDERED || this == RECEIVING;
	}

	public static PurchaseOrderStatus fromCode(int code) {
		for (PurchaseOrderStatus value : values()) {
			if (value.code == code) {
				return value;
			}
		}
		throw new IllegalArgumentException("Mã không hợp lệ cho PurchaseOrderStatus: " + code);
	}
}
