package com.omegabook.server.common;

import java.util.LinkedHashMap;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.ConcurrencyFailureException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

import com.omegabook.common.error.ApiErrorCode;
import com.omegabook.server.config.OmegaProperties;

/**
 * Chuyển mọi lỗi thành ProblemDetail có {@code code} (mã nghiệp vụ) và
 * {@code detail} (thông báo tiếng Việt). Lỗi không lường trước chỉ trả thông báo
 * chung, chi tiết được ghi log ở server.
 */
@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

	private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

	/** Dung lượng file tải lên tối đa để báo trong thông báo khi Tomcat không cho biết giới hạn. */
	private final long uploadLimitBytes;

	public GlobalExceptionHandler(OmegaProperties properties) {
		this.uploadLimitBytes = properties.productImport().maxFileSize().toBytes();
	}

	@ExceptionHandler(ApiException.class)
	ResponseEntity<ProblemDetail> handleApiException(ApiException ex) {
		ProblemDetail problem = Problems.of(ex);
		return ResponseEntity.status(problem.getStatus()).body(problem);
	}

	@ExceptionHandler(ConcurrencyFailureException.class)
	ResponseEntity<ProblemDetail> handleConcurrency(ConcurrencyFailureException ex) {
		log.warn("Xung đột cập nhật đồng thời: {}", ex.getMessage());
		ProblemDetail problem = Problems.of(ApiErrorCode.CONCURRENT_UPDATE,
				ApiErrorCode.CONCURRENT_UPDATE.defaultMessage());
		return ResponseEntity.status(problem.getStatus()).body(problem);
	}

	@ExceptionHandler(AccessDeniedException.class)
	ResponseEntity<ProblemDetail> handleAccessDenied(AccessDeniedException ex) {
		ProblemDetail problem = Problems.of(ApiErrorCode.ACCESS_DENIED, ApiErrorCode.ACCESS_DENIED.defaultMessage());
		return ResponseEntity.status(problem.getStatus()).body(problem);
	}

	@ExceptionHandler(Exception.class)
	ResponseEntity<ProblemDetail> handleUnexpected(Exception ex) {
		log.error("Lỗi không mong muốn", ex);
		ProblemDetail problem = Problems.of(ApiErrorCode.INTERNAL_ERROR, ApiErrorCode.INTERNAL_ERROR.defaultMessage());
		return ResponseEntity.status(problem.getStatus()).body(problem);
	}

	@Override
	protected ResponseEntity<Object> handleMethodArgumentNotValid(MethodArgumentNotValidException ex,
			HttpHeaders headers, HttpStatusCode status, WebRequest request) {
		Map<String, String> errors = new LinkedHashMap<>();
		for (FieldError error : ex.getBindingResult().getFieldErrors()) {
			errors.putIfAbsent(error.getField(), error.getDefaultMessage());
		}
		ex.getBindingResult().getGlobalErrors()
				.forEach(error -> errors.putIfAbsent(error.getObjectName(), error.getDefaultMessage()));
		ProblemDetail problem = Problems.of(ApiErrorCode.VALIDATION_FAILED,
				ApiErrorCode.VALIDATION_FAILED.defaultMessage());
		problem.setProperty("errors", errors);
		return ResponseEntity.status(problem.getStatus()).headers(headers).body(problem);
	}

	/**
	 * File tải lên vượt giới hạn multipart ({@code spring.servlet.multipart.max-file-size}, {@code max-request-size}):
	 * báo rõ bằng tiếng Việt thay vì lỗi định dạng chung.
	 */
	@Override
	protected ResponseEntity<Object> handleMaxUploadSizeExceededException(MaxUploadSizeExceededException ex,
			HttpHeaders headers, HttpStatusCode status, WebRequest request) {
		log.warn("File tải lên quá lớn: {}", ex.getMessage());
		long limit = ex.getMaxUploadSize() > 0 ? ex.getMaxUploadSize() : uploadLimitBytes;
		ProblemDetail problem = Problems.of(ApiErrorCode.FILE_TOO_LARGE, uploadLimitMessage(limit));
		problem.setProperty("maxBytes", limit);
		return ResponseEntity.status(problem.getStatus()).body(problem);
	}

	/** Thông báo khi file tải lên quá lớn (dùng chung cho giới hạn multipart và giới hạn của chức năng nhập). */
	public static String uploadLimitMessage(long maxBytes) {
		String limit = maxBytes > 0 ? " (tối đa " + (maxBytes >= 1024 * 1024 ? maxBytes / (1024 * 1024) + " MB"
				: maxBytes / 1024 + " KB") + ")" : "";
		return "File vượt quá dung lượng cho phép" + limit + ". Hãy giảm số dòng hoặc nén ảnh trong file rồi thử lại";
	}

	/** Các lỗi Spring MVC khác (JSON sai định dạng, sai method, ...) - bổ sung mã lỗi. */
	@Override
	protected ResponseEntity<Object> handleExceptionInternal(Exception ex, Object body, HttpHeaders headers,
			HttpStatusCode statusCode, WebRequest request) {
		ResponseEntity<Object> response = super.handleExceptionInternal(ex, body, headers, statusCode, request);
		if (response != null && response.getBody() instanceof ProblemDetail problem
				&& (problem.getProperties() == null || !problem.getProperties().containsKey(Problems.CODE))) {
			ApiErrorCode code = statusCode.value() == HttpStatus.NOT_FOUND.value() ? ApiErrorCode.NOT_FOUND
					: statusCode.is5xxServerError() ? ApiErrorCode.INTERNAL_ERROR : ApiErrorCode.MALFORMED_REQUEST;
			problem.setProperty(Problems.CODE, code.name());
			if (statusCode.is4xxClientError() && code == ApiErrorCode.MALFORMED_REQUEST) {
				log.warn("Yêu cầu không hợp lệ: {}", ex.getMessage());
				problem.setDetail(ApiErrorCode.MALFORMED_REQUEST.defaultMessage());
			}
		}
		return response;
	}
}
