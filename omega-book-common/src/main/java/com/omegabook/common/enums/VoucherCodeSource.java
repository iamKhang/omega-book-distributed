package com.omegabook.common.enums;

/** Nguồn gốc mã voucher. */
public enum VoucherCodeSource {
	/** Hệ thống sinh: tiền tố + 8 kí tự ngẫu nhiên + 1 kí tự kiểm tra. */
	GENERATED("Sinh tự động"),
	/** Mã của đối tác nhập từ Excel: chữ, số, không có kí tự kiểm tra. */
	IMPORTED("Nhập từ file");

	private final String displayName;

	VoucherCodeSource(String displayName) {
		this.displayName = displayName;
	}

	public String displayName() {
		return displayName;
	}
}
