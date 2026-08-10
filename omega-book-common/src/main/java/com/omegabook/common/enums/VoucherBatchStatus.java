package com.omegabook.common.enums;

/**
 * Trạng thái đợt phát hành voucher khi hiển thị. CSDL chỉ lưu DRAFT, ACTIVE, STOPPED; "Hết hạn" suy ra từ ngày kết
 * thúc của đợt đã kích hoạt (đợt chỉ có hạn "N ngày kể từ khi phát hành" thì không bao giờ hết hạn).
 */
public enum VoucherBatchStatus {
	/** Nháp: sinh, nhập mã được nhưng chưa phát hành được; xoá được. */
	DRAFT("Nháp"),
	/** Đang chạy: phát hành được, mã đã phát hành dùng được theo hạn của từng mã. */
	ACTIVE("Đang chạy"),
	/** Đã kích hoạt nhưng đã qua ngày kết thúc của đợt (suy ra, không lưu). Mã đã phát hành giữ hạn riêng. */
	ENDED("Hết hạn"),
	/** Đã dừng: mọi mã chưa dùng mất hiệu lực ngay. */
	STOPPED("Đã dừng");

	private final String displayName;

	VoucherBatchStatus(String displayName) {
		this.displayName = displayName;
	}

	public String displayName() {
		return displayName;
	}
}
