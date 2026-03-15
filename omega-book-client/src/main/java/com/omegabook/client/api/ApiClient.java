package com.omegabook.client.api;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicReference;
import java.util.logging.Level;
import java.util.logging.Logger;

import com.omegabook.common.error.ApiError;

import tools.jackson.core.JacksonException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.JavaType;
import tools.jackson.databind.json.JsonMapper;

/**
 * HTTP client dùng chung: gửi/nhận JSON, gắn access token và chuyển lỗi của
 * server thành {@link ApiException}.
 * <p>
 * Mọi phương thức đều chặn (blocking): không gọi trên luồng giao diện (EDT).
 */
public final class ApiClient {

	private static final Logger LOGGER = Logger.getLogger(ApiClient.class.getName());
	private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(5);
	private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(20);
	private static final String JSON_ACCEPT = "application/json, application/problem+json";

	private final URI baseUri;
	private final HttpClient http;
	private final JsonMapper json;
	private final AtomicReference<String> accessToken = new AtomicReference<>();
	private volatile Runnable sessionExpiredListener = () -> {
	};

	public ApiClient(URI baseUri) {
		this.baseUri = Objects.requireNonNull(baseUri);
		this.http = HttpClient.newBuilder().connectTimeout(CONNECT_TIMEOUT).build();
		this.json = JsonMapper.builder().disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES).build();
	}

	public URI baseUri() {
		return baseUri;
	}

	public void setAccessToken(String token) {
		accessToken.set(token);
	}

	public String accessToken() {
		return accessToken.get();
	}

	public boolean hasAccessToken() {
		return accessToken.get() != null;
	}

	/** Xóa token nếu nó vẫn là {@code expected} (không xóa nhầm token của phiên đăng nhập mới). */
	public void clearAccessToken(String expected) {
		if (expected != null) {
			accessToken.compareAndSet(expected, null);
		}
	}

	/** Được gọi (trên luồng nền) khi server báo phiên đăng nhập không còn hiệu lực. */
	public void setSessionExpiredListener(Runnable listener) {
		this.sessionExpiredListener = listener == null ? () -> {
		} : listener;
	}

	public <T> T get(String path, Class<T> type) {
		return send("GET", path, null, json.constructType(type), accessToken.get());
	}

	public <T> T get(String path, TypeReference<T> type) {
		return send("GET", path, null, json.getTypeFactory().constructType(type), accessToken.get());
	}

	public <T> T post(String path, Object body, Class<T> type) {
		return send("POST", path, body, json.constructType(type), accessToken.get());
	}

	/** Gửi bằng một token cụ thể thay vì token hiện tại (dùng khi đăng xuất phiên cũ). */
	public <T> T postWithToken(String token, String path, Object body, Class<T> type) {
		return send("POST", path, body, json.constructType(type), token);
	}

	public <T> T put(String path, Object body, Class<T> type) {
		return send("PUT", path, body, json.constructType(type), accessToken.get());
	}

	public <T> T delete(String path, Class<T> type) {
		return send("DELETE", path, null, json.constructType(type), accessToken.get());
	}

	/** Tải nội dung nhị phân (ví dụ ảnh sản phẩm). */
	public byte[] getBytes(String path) {
		return exchange("GET", path, HttpRequest.BodyPublishers.noBody(), null, "*/*", accessToken.get());
	}

	/** Gửi nội dung nhị phân (ví dụ ảnh sản phẩm) bằng PUT, bỏ qua thân phản hồi. */
	public void putBytes(String path, byte[] data, String contentType) {
		exchange("PUT", path, HttpRequest.BodyPublishers.ofByteArray(data), contentType, JSON_ACCEPT,
				accessToken.get());
	}

	private <T> T send(String method, String path, Object body, JavaType responseType, String token) {
		HttpRequest.BodyPublisher publisher = body == null ? HttpRequest.BodyPublishers.noBody()
				: HttpRequest.BodyPublishers.ofString(json.writeValueAsString(body), StandardCharsets.UTF_8);
		byte[] response = exchange(method, path, publisher, body == null ? null : "application/json", JSON_ACCEPT,
				token);
		String text = new String(response, StandardCharsets.UTF_8);
		if (responseType.getRawClass() == Void.class || text.isBlank()) {
			return null;
		}
		try {
			return json.readValue(text, responseType);
		} catch (JacksonException e) {
			LOGGER.log(Level.SEVERE, "Không đọc được phản hồi của " + method + " " + path, e);
			throw new ApiException(200, null, "Phản hồi của máy chủ không hợp lệ", e);
		}
	}

	private byte[] exchange(String method, String path, HttpRequest.BodyPublisher body, String contentType,
			String accept, String token) {
		HttpRequest.Builder request = HttpRequest.newBuilder(baseUri.resolve(path)).timeout(REQUEST_TIMEOUT)
				.header("Accept", accept).method(method, body);
		if (token != null) {
			request.header("Authorization", "Bearer " + token);
		}
		if (contentType != null) {
			request.header("Content-Type", contentType);
		}
		HttpResponse<byte[]> response;
		try {
			response = http.send(request.build(), HttpResponse.BodyHandlers.ofByteArray());
		} catch (IOException e) {
			throw new ApiException(0, null, "Không thể kết nối đến máy chủ " + baseUri + ". Vui lòng kiểm tra mạng hoặc máy chủ.", e);
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			throw new ApiException(0, null, "Yêu cầu tới máy chủ đã bị hủy", e);
		}
		int status = response.statusCode();
		byte[] responseBody = response.body() == null ? new byte[0] : response.body();
		if (status >= 400) {
			ApiException error = toException(status, new String(responseBody, StandardCharsets.UTF_8));
			// Chỉ báo hết phiên khi token bị từ chối vẫn là token đang dùng
			if (error.isSessionExpired() && token != null && accessToken.compareAndSet(token, null)) {
				sessionExpiredListener.run();
			}
			throw error;
		}
		return responseBody;
	}

	private ApiException toException(int status, String body) {
		ApiError error = null;
		if (body != null && !body.isBlank()) {
			try {
				error = json.readValue(body, ApiError.class);
			} catch (JacksonException e) {
				LOGGER.log(Level.FINE, "Phản hồi lỗi không phải JSON: {0}", body);
			}
		}
		String message = error != null && error.detail() != null && !error.detail().isBlank() ? error.detail()
				: defaultMessage(status);
		// Lỗi dữ liệu nhập: hiển thị lỗi của trường đầu tiên thay cho câu chung "Dữ liệu gửi lên không hợp lệ"
		if (error != null && error.errors() != null && !error.errors().isEmpty()) {
			String first = error.errors().values().iterator().next();
			if (first != null && !first.isBlank()) {
				message = first;
			}
		}
		return new ApiException(status, error, message, null);
	}

	private static String defaultMessage(int status) {
		return switch (status) {
		case 401 -> "Phiên đăng nhập đã hết hạn, vui lòng đăng nhập lại";
		case 403 -> "Tài khoản của bạn không có quyền thực hiện chức năng này";
		case 404 -> "Không tìm thấy dữ liệu";
		default -> status >= 500 ? "Máy chủ gặp lỗi, vui lòng thử lại sau" : "Yêu cầu không hợp lệ (HTTP " + status + ")";
		};
	}
}
