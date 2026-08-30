package com.omegabook.common.dto.inventory;

/**
 * Cửa hàng.
 *
 * @param phoneNumber số điện thoại (in trên hoá đơn), có thể {@code null}
 * @param active      {@code false}: đã ngừng hoạt động (vẫn hiện trong lịch sử, thống kê; không chọn được cho chứng từ
 *                    mới). {@code null} (server cũ) coi như đang hoạt động: dùng {@link #operating()}
 */
public record StoreDto(String storeId, String name, String address, String phoneNumber, Boolean active) {

	public StoreDto(String storeId, String name, String address) {
		this(storeId, name, address, null, true);
	}

	/** Đang hoạt động. */
	public boolean operating() {
		return active == null || active;
	}
}
