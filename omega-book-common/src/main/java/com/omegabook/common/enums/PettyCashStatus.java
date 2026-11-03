package com.omegabook.common.enums;

/**
 * Trạng thái phiếu thu, phiếu chi. Không có trạng thái "chờ duyệt": phiếu chi vượt hạn mức phải được duyệt ngay tại
 * quầy lúc lập, nên tiền trong két luôn khớp với phiếu đã lập.
 */
public enum PettyCashStatus {
	/** Có hiệu lực: đã tính vào tiền phải có của ca. */
	DONE("Đã ghi quỹ"),
	/** Đã huỷ (khi ca còn mở): không tính vào ca. */
	VOIDED("Đã huỷ");

	private final String displayName;

	PettyCashStatus(String displayName) {
		this.displayName = displayName;
	}

	public String displayName() {
		return displayName;
	}
}
