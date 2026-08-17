package com.omegabook.client.api;

import com.omegabook.common.error.ApiError;
import com.omegabook.common.error.ApiErrorCode;

/**
 * Lỗi khi gọi REST server. {@link #getMessage()} là thông báo tiếng Việt có thể
 * hiển thị thẳng cho người dùng.
 */
public class ApiException extends RuntimeException {

	private static final long serialVersionUID = 1L;

	/** HTTP status, hoặc 0 nếu không kết nối được tới server. */
	private final int status;
	private final transient ApiError error;

	public ApiException(int status, ApiError error, String message, Throwable cause) {
		super(message, cause);
		this.status = status;
		this.error = error;
	}

	public int status() {
		return status;
	}

	/** Nội dung lỗi server trả về, có thể {@code null} khi lỗi kết nối. */
	public ApiError error() {
		return error;
	}

	/** Mã lỗi nghiệp vụ, {@code null} nếu không có (lỗi kết nối, mã lạ...). */
	public ApiErrorCode code() {
		return error == null ? null : error.errorCode();
	}

	public boolean is(ApiErrorCode code) {
		return code() == code;
	}

	public boolean isConnectionError() {
		return status == 0;
	}

	/** Phiên đăng nhập không còn hiệu lực (hết hạn, đã đăng xuất hoặc bị đăng nhập ở máy khác). */
	public boolean isSessionExpired() {
		return status == 401 && is(ApiErrorCode.UNAUTHENTICATED);
	}
}
