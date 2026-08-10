package com.omegabook.common.enums;

/** Thao tác ghi vào nhật ký voucher (bảng VoucherEvent, chỉ thêm, không sửa). */
public enum VoucherAction {
	BATCH_CREATED("Tạo đợt"),
	BATCH_UPDATED("Sửa đợt"),
	BATCH_ACTIVATED("Kích hoạt đợt"),
	BATCH_STOPPED("Dừng đợt"),
	GENERATED("Sinh mã"),
	IMPORTED("Nhập mã"),
	ISSUED("Phát hành"),
	USED("Dùng mã"),
	RESTORED("Khôi phục mã"),
	CANCELLED("Huỷ mã"),
	EXPORTED("Xuất mã");

	private final String displayName;

	VoucherAction(String displayName) {
		this.displayName = displayName;
	}

	public String displayName() {
		return displayName;
	}
}
