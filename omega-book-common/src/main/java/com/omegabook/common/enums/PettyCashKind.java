package com.omegabook.common.enums;

/**
 * Loại phiếu quỹ tiền mặt ngoài bán hàng (chỉ bản web lập). Thiết kế: {@code docs/quy-tien-mat.md}.
 */
public enum PettyCashKind {
	/** Phiếu chi: tiền ra khỏi két (mua văn phòng phẩm, điện nước, phí giao hàng, tạm ứng...). */
	CASH_OUT("Phiếu chi", "PC"),
	/** Phiếu thu: tiền vào két không phải tiền bán hàng (thu hoàn tạm ứng, bổ sung tiền lẻ, thu khác). */
	CASH_IN("Phiếu thu", "PT");

	private final String displayName;
	private final String prefix;

	PettyCashKind(String displayName, String prefix) {
		this.displayName = displayName;
		this.prefix = prefix;
	}

	public String displayName() {
		return displayName;
	}

	/** Tiền tố mã phiếu (PC, PT) + ddMMyyyy + 4 số. */
	public String prefix() {
		return prefix;
	}
}
