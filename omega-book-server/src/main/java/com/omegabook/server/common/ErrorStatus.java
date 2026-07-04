package com.omegabook.server.common;

import org.springframework.http.HttpStatus;

import com.omegabook.common.error.ApiErrorCode;

/** HTTP status tương ứng với từng mã lỗi nghiệp vụ. */
public final class ErrorStatus {

	private ErrorStatus() {
	}

	public static HttpStatus of(ApiErrorCode code) {
		return switch (code) {
		case VALIDATION_FAILED, MALFORMED_REQUEST, WEAK_PASSWORD, PASSWORD_UNCHANGED -> HttpStatus.BAD_REQUEST;
		case UNAUTHENTICATED, INVALID_CREDENTIALS -> HttpStatus.UNAUTHORIZED;
		case ACCESS_DENIED, ACCOUNT_DISABLED -> HttpStatus.FORBIDDEN;
		case NOT_FOUND, PRODUCT_NOT_FOUND, CUSTOMER_NOT_FOUND, DRAFT_NOT_FOUND, BRAND_NOT_FOUND, SUPPLIER_NOT_FOUND,
				PRODUCT_IMAGE_NOT_FOUND -> HttpStatus.NOT_FOUND;
		case ALREADY_LOGGED_IN, CONCURRENT_UPDATE, INSUFFICIENT_STOCK, DRAFT_LIMIT_REACHED, PHONE_NUMBER_IN_USE,
				DEFAULT_CUSTOMER_LOCKED -> HttpStatus.CONFLICT;
		case PROMOTION_NOT_APPLICABLE, EMPTY_CART, INSUFFICIENT_PAYMENT, INVALID_IMAGE -> HttpStatus.UNPROCESSABLE_CONTENT;
		case INTERNAL_ERROR -> HttpStatus.INTERNAL_SERVER_ERROR;
		};
	}
}
