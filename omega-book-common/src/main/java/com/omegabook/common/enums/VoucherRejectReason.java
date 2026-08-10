package com.omegabook.common.enums;

/**
 * Lí do mã voucher không dùng được cho hoá đơn, trả về trong {@code errors.reason} của lỗi
 * {@code VOUCHER_NOT_APPLICABLE}. Thứ tự khai báo là thứ tự server kiểm tra.
 */
public enum VoucherRejectReason {
	/** Chuỗi nhập không phải dạng mã voucher (kí tự lạ, quá ngắn, quá dài). */
	INVALID_FORMAT("Sai định dạng mã", true),
	NOT_FOUND("Không có mã này", true),
	NOT_ISSUED("Mã chưa phát hành", true),
	CANCELLED("Mã đã huỷ", true),
	/** Mã đã dùng ở hoá đơn khác (thông báo ghi hoá đơn, cửa hàng, thời điểm). */
	USED("Mã đã dùng", false),
	NOT_STARTED("Mã chưa tới ngày dùng", false),
	EXPIRED("Mã đã hết hạn", false),
	BATCH_STOPPED("Đợt phát hành đã dừng", false),
	BATCH_NOT_ACTIVE("Đợt phát hành chưa kích hoạt", false),
	OTHER_STORE("Mã không áp dụng ở cửa hàng này", false),
	/** Mã gắn với khách khác (kể cả khách lẻ dùng mã gắn tên). */
	CUSTOMER_MISMATCH("Mã dành cho khách khác", false),
	MEMBERS_ONLY("Mã chỉ dành cho thành viên", false),
	RANK("Khách chưa đạt hạng thành viên của mã", false),
	/** Hoá đơn chưa đạt giá trị tối thiểu (thông báo ghi số tiền còn thiếu). */
	MIN_SUBTOTAL("Đơn chưa đạt giá trị tối thiểu", false),
	/** Không có dòng nào được giảm (ví dụ cả đơn là hàng đang giảm giá) hoặc số tiền giảm bằng 0. */
	NOTHING_ELIGIBLE("Không có hàng được giảm", false);

	private final String displayName;
	private final boolean failedAttempt;

	VoucherRejectReason(String displayName, boolean failedAttempt) {
		this.displayName = displayName;
		this.failedAttempt = failedAttempt;
	}

	public String displayName() {
		return displayName;
	}

	/**
	 * Lần nhập này tính là một lần nhập sai khi chống dò mã: mã không tồn tại, chưa phát hành, đã huỷ, sai định
	 * dạng. Mã thật nhưng chưa đủ điều kiện (hết hạn, đơn chưa đủ...) không tính.
	 */
	public boolean failedAttempt() {
		return failedAttempt;
	}
}
