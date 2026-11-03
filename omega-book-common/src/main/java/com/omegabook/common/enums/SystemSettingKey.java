package com.omegabook.common.enums;

/**
 * Tham số nghiệp vụ đổi được trên màn hình Cài đặt hệ thống, có hiệu lực ngay không cần khởi động lại server. Giá trị là
 * số nguyên theo {@link #unit()}, trong khoảng {@link #min()}..{@link #max()}. Giá trị mặc định lấy từ
 * {@code application.yml} của server (khoá {@link #property()}); tên hằng được lưu trong CSDL (bảng SystemSetting).
 */
public enum SystemSettingKey {
	RETURN_WINDOW_DAYS("Đổi trả", "Hạn đổi trả", "ngày", 0, 365, "omega.returns.window-days",
			"Khách được đổi trả trong số ngày này kể từ ngày mua (tính cả ngày cuối). 0: chỉ trong ngày mua."),
	REFUND_DAYS("Đổi trả", "Hạn hoàn tiền chuyển khoản", "ngày", 1, 90, "omega.returns.refund-days",
			"Kế toán phải chuyển khoản hoàn tiền trong số ngày này kể từ lúc đơn đổi trả được xác nhận."),
	MAX_DRAFTS_PER_EMPLOYEE("Bán hàng", "Số đơn tạm tối đa mỗi nhân viên", "đơn", 1, 50,
			"omega.sales.max-drafts-per-employee", "Đủ số này thì nhân viên phải xử lí đơn tạm cũ trước khi lưu tạm đơn mới."),
	DRAFT_MAX_AGE_HOURS("Bán hàng", "Đơn tạm tự xoá sau", "giờ", 1, 720, "omega.sales.draft-cleanup.max-age",
			"Đơn lưu tạm cũ hơn mức này được tự xoá (mỗi giờ kiểm tra một lần)."),
	VOUCHER_MAX_FAILED_ATTEMPTS("Voucher", "Số lần nhập sai voucher", "lần", 1, 100,
			"omega.vouchers.max-failed-attempts",
			"Nhập sai đủ số lần này trong khoảng thời gian bên dưới thì ô voucher của thu ngân bị khoá, quản lí mở khoá."),
	VOUCHER_FAILED_WINDOW_MINUTES("Voucher", "Khoảng thời gian đếm lần nhập sai", "phút", 1, 1440,
			"omega.vouchers.failed-attempt-window", "Lần nhập sai cũ hơn khoảng này không còn được đếm."),
	MAX_IMAGES_PER_PRODUCT("Ảnh sản phẩm", "Số ảnh tối đa mỗi sản phẩm", "ảnh", 1, 30,
			"omega.catalog.max-images-per-product", "Ảnh đầu tiên là ảnh chính. Sản phẩm đang có nhiều ảnh hơn vẫn giữ ảnh cũ."),
	MAX_IMAGE_MEGABYTES("Ảnh sản phẩm", "Dung lượng tối đa mỗi ảnh", "MB", 1, 20, "omega.catalog.max-image-bytes",
			"Áp dụng cả cho ảnh trong file Excel nhập sản phẩm (file Excel tối đa 50 MB, đặt ở cấu hình server)."),
	PETTY_CASH_APPROVAL_LIMIT("Quỹ tiền mặt", "Hạn mức phiếu chi không cần duyệt", "đ", 0, 1_000_000_000,
			"omega.petty-cash.approval-limit",
			"Phiếu chi lớn hơn số này phải được quản lí duyệt ngay tại quầy (người lập có quyền duyệt, hoặc quản lí nhập mật khẩu). 0: phiếu chi nào cũng cần duyệt.");

	private final String group;
	private final String label;
	private final String unit;
	private final int min;
	private final int max;
	private final String property;
	private final String description;

	SystemSettingKey(String group, String label, String unit, int min, int max, String property, String description) {
		this.group = group;
		this.label = label;
		this.unit = unit;
		this.min = min;
		this.max = max;
		this.property = property;
		this.description = description;
	}

	/** Nhóm trên màn hình (Đổi trả, Bán hàng...). */
	public String group() {
		return group;
	}

	public String label() {
		return label;
	}

	public String unit() {
		return unit;
	}

	public int min() {
		return min;
	}

	public int max() {
		return max;
	}

	/** Khoá trong application.yml cho giá trị mặc định. */
	public String property() {
		return property;
	}

	public String description() {
		return description;
	}

	public boolean accepts(int value) {
		return value >= min && value <= max;
	}
}
