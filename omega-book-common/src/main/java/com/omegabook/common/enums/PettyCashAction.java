package com.omegabook.common.enums;

/** Một dòng lịch sử của phiếu thu, phiếu chi. */
public enum PettyCashAction {
	CREATED("Lập phiếu"),
	/** Phiếu chi vượt hạn mức được duyệt lúc lập (người lập có quyền duyệt, hoặc quản lí nhập mật khẩu). */
	APPROVED("Duyệt chi vượt hạn mức"),
	VOIDED("Huỷ phiếu");

	private final String displayName;

	PettyCashAction(String displayName) {
		this.displayName = displayName;
	}

	public String displayName() {
		return displayName;
	}
}
