package com.omegabook.common.api;

/** Header, cookie dùng chung giữa máy chủ và các client (ngoài header phiên bản ở {@code ReleaseProtocol}). */
public final class ApiHeaders {

	/**
	 * Cookie mang mã máy quầy web (chuỗi ngẫu nhiên, máy chủ chỉ lưu SHA-256). {@code HttpOnly}, {@code SameSite=Strict},
	 * {@code Path=/api}: JavaScript không đọc được, chỉ gửi kèm yêu cầu cùng nguồn. Chỉ để biết trình duyệt là quầy
	 * nào; mọi thao tác vẫn cần đăng nhập.
	 */
	public static final String DEVICE_COOKIE = "OMEGA_DEVICE";

	/**
	 * Cookie mang JWT của phiên đăng nhập bản web ({@code HttpOnly}, {@code SameSite=Strict}, {@code Path=/api}, hạn như
	 * token). Máy chủ chỉ đọc cookie này ở yêu cầu có header {@code X-Omega-Client-App: web} và không có
	 * {@code Authorization}; JavaFX, Swing vẫn gửi {@code Authorization: Bearer}.
	 */
	public static final String SESSION_COOKIE = "OMEGA_SESSION";

	/**
	 * Cookie đọc được bằng JavaScript ({@code Path=/}, giá trị {@code 1}, cùng hạn với {@link #SESSION_COOKIE}): chỉ báo
	 * cho trang web biết nên hỏi lại phiên ({@code GET /api/auth/me}) khi mở lại trang, không mang bí mật nào.
	 */
	public static final String SIGNED_IN_COOKIE = "OMEGA_SIGNED_IN";

	/** Cookie chống CSRF (token đôi): JavaScript đọc được, gửi lại trong header {@link #CSRF_HEADER}. */
	public static final String CSRF_COOKIE = "XSRF-TOKEN";

	/** Header mang lại giá trị cookie {@link #CSRF_COOKIE} ở mọi yêu cầu đổi dữ liệu xác thực bằng cookie. */
	public static final String CSRF_HEADER = "X-XSRF-TOKEN";

	private ApiHeaders() {
	}
}
