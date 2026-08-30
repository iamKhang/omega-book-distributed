package com.omegabook.common.enums;

/** Việc còn dở làm cửa hàng chưa ngừng hoạt động được. */
public enum StoreBlocker {
	OPEN_CASH_SESSION("Ca thu ngân chưa kết", "Kết ca (hoặc quản lý kết ca hộ) ở Quỹ tiền mặt › Ca thu ngân."),
	UNCLOSED_DAY("Ngày chưa kết toán", "Kết toán các ngày này ở Quỹ tiền mặt › Kết toán ngày."),
	TRANSFER_IN_TRANSIT("Phiếu chuyển kho đang đi đường",
			"Cửa hàng nhận xác nhận nhận hàng, hoặc cửa hàng gửi huỷ phiếu, ở Kho › Chuyển kho."),
	PURCHASE_ORDER_OPEN("Đơn đặt hàng chưa xong", "Nhận nốt hàng, đóng hoặc huỷ đơn ở Nhập hàng › Đơn đặt hàng."),
	STOCKTAKE_OPEN("Phiếu kiểm kê đang mở", "Cân bằng hoặc huỷ phiếu ở Kho › Kiểm kê."),
	RETURN_PENDING("Đơn đổi trả chờ xác nhận", "Xác nhận hoặc từ chối đơn ở Đổi trả › Quản lí đơn đổi trả.");

	private final String displayName;
	private final String howToResolve;

	StoreBlocker(String displayName, String howToResolve) {
		this.displayName = displayName;
		this.howToResolve = howToResolve;
	}

	public String displayName() {
		return displayName;
	}

	public String howToResolve() {
		return howToResolve;
	}
}
