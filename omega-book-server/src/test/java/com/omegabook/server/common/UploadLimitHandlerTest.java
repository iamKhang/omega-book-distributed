package com.omegabook.server.common;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.MapConfigurationPropertySource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.ServletWebRequest;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

import com.omegabook.common.error.ApiErrorCode;
import com.omegabook.server.config.OmegaProperties;

/**
 * File vượt giới hạn multipart: MockMvc không áp giới hạn này nên gọi thẳng hàm xử lý lỗi (cùng package).
 */
class UploadLimitHandlerTest {

	private static GlobalExceptionHandler handler(String maxFileSize) {
		OmegaProperties properties = new Binder(new MapConfigurationPropertySource(
				Map.of("omega.product-import.max-file-size", maxFileSize))).bindOrCreate("omega", OmegaProperties.class);
		return new GlobalExceptionHandler(properties);
	}

	private static ProblemDetail handle(GlobalExceptionHandler handler, MaxUploadSizeExceededException e) {
		ResponseEntity<Object> response = handler.handleMaxUploadSizeExceededException(e, new HttpHeaders(),
				HttpStatus.PAYLOAD_TOO_LARGE, new ServletWebRequest(new MockHttpServletRequest()));
		assertThat(response.getStatusCode().value()).isEqualTo(413);
		return (ProblemDetail) response.getBody();
	}

	@Test
	void tooLargeUploadGetsAVietnameseMessageWithTheLimit() {
		ProblemDetail problem = handle(handler("50MB"), new MaxUploadSizeExceededException(52L * 1024 * 1024));

		assertThat(problem.getProperties()).containsEntry(Problems.CODE, ApiErrorCode.FILE_TOO_LARGE.name())
				.containsEntry("maxBytes", 52L * 1024 * 1024);
		assertThat(problem.getDetail()).contains("vượt quá dung lượng").contains("tối đa 52 MB");
	}

	@Test
	void unknownContainerLimitFallsBackToTheImportLimit() {
		ProblemDetail problem = handle(handler("20MB"), new MaxUploadSizeExceededException(-1));

		assertThat(problem.getProperties()).containsEntry("maxBytes", 20L * 1024 * 1024);
		assertThat(problem.getDetail()).contains("tối đa 20 MB");
	}

	@Test
	void messageWorksWithoutALimit() {
		assertThat(GlobalExceptionHandler.uploadLimitMessage(0)).startsWith("File vượt quá dung lượng cho phép.");
		assertThat(GlobalExceptionHandler.uploadLimitMessage(512 * 1024)).contains("tối đa 512 KB");
	}
}
