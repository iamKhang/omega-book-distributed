package com.omegabook.server.openapi;

import java.util.Map;

import com.omegabook.common.error.ApiErrorCode;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Dạng lỗi của mọi endpoint (ProblemDetail, RFC 9457) như {@code com.omegabook.server.common.Problems} tạo ra. Chỉ
 * dùng để mô tả trong OpenAPI (client web sinh kiểu TypeScript từ đây), máy chủ không dùng lớp này để trả lỗi.
 *
 * @param detail lời nhắn tiếng Việt để hiện cho người dùng
 * @param code   mã lỗi nghiệp vụ; client dựa vào mã, không dựa vào lời nhắn
 * @param errors lỗi theo trường của biểu mẫu khi {@code code = VALIDATION_FAILED}
 */
@Schema(name = "ApiProblem", description = "Lỗi trả về (application/problem+json). Có thể có thêm thuộc tính theo "
		+ "từng mã lỗi, ví dụ registerId, sessionId, permission.", additionalProperties = Schema.AdditionalPropertiesValue.TRUE)
public record ApiProblem(@Schema(requiredMode = Schema.RequiredMode.REQUIRED) String type,
		@Schema(requiredMode = Schema.RequiredMode.REQUIRED) String title,
		@Schema(requiredMode = Schema.RequiredMode.REQUIRED) int status, String detail, String instance,
		ApiErrorCode code, Map<String, String> errors) {
}
