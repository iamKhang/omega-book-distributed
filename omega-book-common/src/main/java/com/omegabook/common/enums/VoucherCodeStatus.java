package com.omegabook.common.enums;

/**
 * Trạng thái một mã voucher. CSDL lưu NEW, ISSUED, USED, CANCELLED; {@link #EXPIRED} chỉ dùng khi hiển thị, lọc: mã
 * đã phát hành mà hạn dùng đã qua.
 */
public enum VoucherCodeStatus {
	/** Đã tạo nhưng chưa phát hành, chưa có giá trị (mất phiếu ở trạng thái này thì không sao). */
	NEW("Chưa phát hành"),
	/** Đã phát hành: dùng được nếu còn hạn và đủ điều kiện. */
	ISSUED("Đã phát hành"),
	/** Đã dùng trên một hoá đơn. */
	USED("Đã dùng"),
	/** Đã phát hành nhưng quá hạn dùng mà chưa dùng (suy ra, không lưu). */
	EXPIRED("Hết hạn"),
	/** Đã huỷ, không khôi phục được. */
	CANCELLED("Đã huỷ");

	private final String displayName;

	VoucherCodeStatus(String displayName) {
		this.displayName = displayName;
	}

	public String displayName() {
		return displayName;
	}

	/** Trạng thái được lưu trong CSDL (khác {@link #EXPIRED}). */
	public boolean stored() {
		return this != EXPIRED;
	}
}
