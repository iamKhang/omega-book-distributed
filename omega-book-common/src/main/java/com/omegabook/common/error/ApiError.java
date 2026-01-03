package com.omegabook.common.error;

import java.util.Map;

/**
 * Dạng rút gọn của ProblemDetail (RFC 9457) mà server trả về khi có lỗi.
 *
 * @param title       tiêu đề ngắn theo HTTP status
 * @param status      HTTP status
 * @param detail      thông báo tiếng Việt để hiển thị cho người dùng
 * @param code        mã lỗi nghiệp vụ, xem {@link ApiErrorCode}
 * @param errors      lỗi theo từng trường dữ liệu (khi {@code code = VALIDATION_FAILED})
 * @param productId   sản phẩm gây lỗi (khi {@code code = INSUFFICIENT_STOCK / PRODUCT_NOT_FOUND})
 * @param available   số lượng còn trong kho (khi {@code code = INSUFFICIENT_STOCK})
 */
public record ApiError(String title, int status, String detail, String code, Map<String, String> errors,
		String productId, Integer available) {

	/** Mã lỗi dạng enum, hoặc {@code null} nếu server trả về mã không biết. */
	public ApiErrorCode errorCode() {
		if (code == null) {
			return null;
		}
		try {
			return ApiErrorCode.valueOf(code);
		} catch (IllegalArgumentException e) {
			return null;
		}
	}
}
