package com.omegabook.common.api;

/** Header, cookie dùng chung giữa máy chủ và các client (ngoài header phiên bản ở {@code ReleaseProtocol}). */
public final class ApiHeaders {

	/**
	 * Cookie mang mã máy quầy web (chuỗi ngẫu nhiên, máy chủ chỉ lưu SHA-256). {@code HttpOnly}, {@code SameSite=Strict},
	 * {@code Path=/api}: JavaScript không đọc được, chỉ gửi kèm yêu cầu cùng nguồn. Chỉ để biết trình duyệt là quầy
	 * nào; mọi thao tác vẫn cần đăng nhập (Bearer).
	 */
	public static final String DEVICE_COOKIE = "OMEGA_DEVICE";

	private ApiHeaders() {
	}
}
