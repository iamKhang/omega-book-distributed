package com.omegabook.server.payments.gateway;

/**
 * Nơi cổng ghi nhật ký từng lời gọi. {@code payload} phải đã bỏ chữ kí, khoá ({@link Sanitizer}).
 */
@FunctionalInterface
public interface GatewayAudit {

	void record(String kind, String outcome, Integer httpStatus, String resultCode, String message, String payload);

	GatewayAudit NONE = (kind, outcome, httpStatus, resultCode, message, payload) -> {
	};
}
