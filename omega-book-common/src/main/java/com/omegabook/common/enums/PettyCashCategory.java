package com.omegabook.common.enums;

/**
 * Khoản mục của phiếu thu, phiếu chi. Danh sách cố định trong code (tên hằng lưu trong CSDL, bảng PettyCash); thêm
 * khoản mục thì thêm hằng và sửa ràng buộc CHECK của bảng bằng migration.
 */
public enum PettyCashCategory {
	OFFICE_SUPPLIES(PettyCashKind.CASH_OUT, "Mua văn phòng phẩm"),
	UTILITIES(PettyCashKind.CASH_OUT, "Tiền điện, nước, internet"),
	SHIPPING(PettyCashKind.CASH_OUT, "Phí giao hàng, vận chuyển"),
	ADVANCE(PettyCashKind.CASH_OUT, "Tạm ứng cho nhân viên"),
	OTHER_OUT(PettyCashKind.CASH_OUT, "Chi khác"),
	ADVANCE_RETURN(PettyCashKind.CASH_IN, "Thu hoàn tạm ứng"),
	FLOAT_TOP_UP(PettyCashKind.CASH_IN, "Bổ sung tiền lẻ vào két"),
	OTHER_IN(PettyCashKind.CASH_IN, "Thu khác");

	private final PettyCashKind kind;
	private final String displayName;

	PettyCashCategory(PettyCashKind kind, String displayName) {
		this.kind = kind;
		this.displayName = displayName;
	}

	/** Khoản mục chỉ dùng cho một loại phiếu. */
	public PettyCashKind kind() {
		return kind;
	}

	public String displayName() {
		return displayName;
	}
}
