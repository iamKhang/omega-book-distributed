package com.omegabook.common.enums;

/** Trạng thái một lần nhập sản phẩm từ Excel. Tên hằng được lưu trong CSDL (ProductImport.status). */
public enum ProductImportStatus {
	/** Đã đọc và kiểm tra file, chờ người dùng bấm ghi (tối đa 24 giờ). */
	VALIDATED("Đã kiểm tra"),
	/** Đã ghi các dòng hợp lệ. */
	COMMITTED("Đã ghi"),
	/** Quá 24 giờ chưa ghi, ảnh tạm đã bị xoá. */
	EXPIRED("Hết hạn"),
	/** Người dùng huỷ. */
	CANCELLED("Đã huỷ");

	private final String displayName;

	ProductImportStatus(String displayName) {
		this.displayName = displayName;
	}

	public String displayName() {
		return displayName;
	}
}
