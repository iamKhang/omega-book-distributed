package com.omegabook.common.enums;

/** Trạng thái một bản phát hành máy quầy. Tên hằng lưu trong CSDL (bảng ClientRelease). */
public enum ClientReleaseStatus {
	/** Đã tải lên và kiểm tra, máy quầy chưa thấy. */
	DRAFT("Bản nháp"),
	/** Máy quầy của nền tảng này tải về và cài ở lần mở ứng dụng kế tiếp. */
	PUBLISHED("Đã phát hành"),
	/** Thu hồi: máy chưa cài thì không cài nữa; máy đã cài vẫn giữ (muốn lùi phải phát hành bản mới hơn). */
	WITHDRAWN("Đã thu hồi");

	private final String displayName;

	ClientReleaseStatus(String displayName) {
		this.displayName = displayName;
	}

	public String displayName() {
		return displayName;
	}
}
