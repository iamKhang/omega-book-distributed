package com.omegabook.common.enums;

/** Kết quả của một dòng trong file nhập. Tên hằng được lưu trong CSDL (ProductImportRow.outcome). */
public enum ProductImportOutcome {
	/** Dòng hợp lệ, sẽ được thêm khi ghi. */
	CREATE("Thêm mới"),
	/** ISBN hoặc mã vạch trùng một sản phẩm đã có: không thêm (chức năng nhập chỉ thêm mới). */
	SKIP("Bỏ qua"),
	/** Dòng có lỗi, không thêm; có trong file lỗi. */
	ERROR("Lỗi"),
	/** Đã thêm khi ghi. */
	CREATED("Đã thêm"),
	/** Hợp lệ lúc kiểm tra nhưng lỗi lúc ghi (ví dụ ISBN vừa bị sản phẩm khác dùng); có trong file lỗi. */
	FAILED("Lỗi khi ghi");

	private final String displayName;

	ProductImportOutcome(String displayName) {
		this.displayName = displayName;
	}

	public String displayName() {
		return displayName;
	}

	/** Dòng nằm trong file lỗi. */
	public boolean isError() {
		return this == ERROR || this == FAILED;
	}
}
