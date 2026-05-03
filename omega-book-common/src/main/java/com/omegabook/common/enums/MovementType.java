package com.omegabook.common.enums;

/** Loại biến động trên thẻ kho. */
public enum MovementType {
	OPENING(0, "Tồn đầu kỳ"),
	SALE(1, "Bán hàng"),
	CUSTOMER_RETURN(2, "Khách trả hàng"),
	EXCHANGE_OUT(3, "Xuất hàng đổi"),
	PURCHASE_RECEIPT(4, "Nhập hàng"),
	SUPPLIER_RETURN(5, "Trả hàng nhà cung cấp"),
	TRANSFER_OUT(6, "Chuyển kho đi"),
	TRANSFER_IN(7, "Nhận chuyển kho"),
	TRANSFER_CANCEL(8, "Huỷ chuyển kho"),
	STOCKTAKE(9, "Điều chỉnh kiểm kê"),
	WRITE_OFF(10, "Xuất huỷ");

	private final int code;
	private final String displayName;

	MovementType(int code, String displayName) {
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

	public static MovementType fromCode(int code) {
		for (MovementType value : values()) {
			if (value.code == code) {
				return value;
			}
		}
		throw new IllegalArgumentException("Mã không hợp lệ cho MovementType: " + code);
	}
}
