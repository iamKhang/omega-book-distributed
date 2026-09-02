package com.omegabook.client.api;

import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import java.util.logging.Level;
import java.util.logging.Logger;

import com.omegabook.common.error.ApiError;
import com.omegabook.common.error.ApiErrorCode;
import com.omegabook.common.release.ReleaseProtocol;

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

	/** Ứng dụng, phiên bản, nền tảng gửi kèm mọi yêu cầu (header {@code X-Omega-Client-*}); đặt một lần lúc khởi động. */
	private static volatile ClientIdentity identity = ClientIdentity.UNKNOWN;

	private final URI baseUri;
	private final HttpClient http;
	private final JsonMapper json;
	private final AtomicReference<String> accessToken = new AtomicReference<>();
	private volatile Runnable sessionExpiredListener = () -> {
	};

	public ApiClient(URI baseUri) {
		this.baseUri = Objects.requireNonNull(baseUri);
		this.http = HttpClient.newBuilder().connectTimeout(CONNECT_TIMEOUT).build();
		// Đọc khoan dung: server cũ thiếu trường số mới (vd. tổng PayOS, MoMo) thì nhận 0, không báo lỗi phản hồi
		this.json = JsonMapper.builder().disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
				.disable(DeserializationFeature.FAIL_ON_NULL_FOR_PRIMITIVES).build();
	}

	/** Đặt ứng dụng, phiên bản, nền tảng của máy này cho mọi {@link ApiClient} (máy chủ ghi vào phiên đăng nhập). */
	public static void setClientIdentity(ClientIdentity value) {
		identity = value == null ? ClientIdentity.UNKNOWN : value;
	}

	public static ClientIdentity clientIdentity() {
		return identity;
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

	/**
	 * GET không gửi token (endpoint công khai, ví dụ hỏi bản cập nhật): token hết hạn không làm hỏng yêu cầu và không
	 * báo hết phiên.
	 */
	public <T> T getPublic(String path, Class<T> type) {
		return send("GET", path, null, json.constructType(type), null);
	}

	public <T> T post(String path, Object body, Class<T> type) {
		return send("POST", path, body, json.constructType(type), accessToken.get());
	}

	public <T> T post(String path, Object body, TypeReference<T> type) {
		return send("POST", path, body, json.getTypeFactory().constructType(type), accessToken.get());
	}

	/** Gửi bằng một token cụ thể thay vì token hiện tại (dùng khi đăng xuất phiên cũ). */
	public <T> T postWithToken(String token, String path, Object body, Class<T> type) {
		return send("POST", path, body, json.constructType(type), token);
	}

	public <T> T put(String path, Object body, Class<T> type) {
		return send("PUT", path, body, json.constructType(type), accessToken.get());
	}

	public <T> T put(String path, Object body, TypeReference<T> type) {
		return send("PUT", path, body, json.getTypeFactory().constructType(type), accessToken.get());
	}

	public <T> T delete(String path, Class<T> type) {
		return send("DELETE", path, null, json.constructType(type), accessToken.get());
	}

	/** Tải nội dung nhị phân (ví dụ ảnh sản phẩm). */
	public byte[] getBytes(String path) {
		return exchange("GET", path, HttpRequest.BodyPublishers.noBody(), null, "*/*", accessToken.get());
	}

	/** Gửi nội dung nhị phân (ví dụ ảnh sản phẩm) bằng POST, đọc phản hồi JSON. */
	public <T> T postBytes(String path, byte[] data, String contentType, Class<T> type) {
		byte[] response = exchange("POST", path, HttpRequest.BodyPublishers.ofByteArray(data), contentType,
				JSON_ACCEPT, accessToken.get());
		return parse("POST", path, response, json.constructType(type));
	}

	/** Như {@link #getBytes(String)} nhưng chờ tối đa {@code timeout} (file lớn do server dựng, ví dụ file Excel). */
	public byte[] getBytes(String path, Duration timeout) {
		return exchange("GET", path, HttpRequest.BodyPublishers.noBody(), null, "*/*", accessToken.get(), timeout);
	}

	/** POST JSON (có thể không có thân), chờ tối đa {@code timeout} thay vì mặc định 20 giây. */
	public <T> T post(String path, Object body, Class<T> type, Duration timeout) {
		HttpRequest.BodyPublisher publisher = body == null ? HttpRequest.BodyPublishers.noBody()
				: HttpRequest.BodyPublishers.ofString(json.writeValueAsString(body), StandardCharsets.UTF_8);
		byte[] response = exchange("POST", path, publisher, body == null ? null : "application/json", JSON_ACCEPT,
				accessToken.get(), timeout);
		return parse("POST", path, response, json.constructType(type));
	}

	/**
	 * Gửi một file dạng {@code multipart/form-data} (một phần tên {@code field}), đọc thẳng từ đĩa (không nạp cả file
	 * vào bộ nhớ), đọc phản hồi JSON.
	 *
	 * @param fileName    tên file gửi kèm (chỉ để server hiển thị); kí tự điều khiển, dấu nháy kép, gạch ngược
	 *                    được thay bằng {@code _}
	 * @param contentType kiểu của phần file
	 * @param timeout     thời gian chờ tối đa cả lúc gửi lẫn lúc server xử lí
	 */
	public <T> T postMultipart(String path, String field, Path file, String fileName, String contentType,
			Class<T> type, Duration timeout) {
		String boundary = "----OmegaBook" + UUID.randomUUID().toString().replace("-", "");
		String head = "--" + boundary + "\r\n" + "Content-Disposition: form-data; name=\"" + headerValue(field)
				+ "\"; filename=\"" + headerValue(fileName) + "\"\r\n" + "Content-Type: " + contentType
				+ "\r\n\r\n";
		String tail = "\r\n--" + boundary + "--\r\n";
		HttpRequest.BodyPublisher body;
		try {
			body = HttpRequest.BodyPublishers.concat(
					HttpRequest.BodyPublishers.ofByteArray(head.getBytes(StandardCharsets.UTF_8)),
					HttpRequest.BodyPublishers.ofFile(file),
					HttpRequest.BodyPublishers.ofByteArray(tail.getBytes(StandardCharsets.UTF_8)));
		} catch (FileNotFoundException e) {
			throw new UncheckedIOException("Không đọc được file " + file, e);
		}
		byte[] response = exchange("POST", path, body, "multipart/form-data; boundary=" + boundary, JSON_ACCEPT,
				accessToken.get(), timeout);
		return parse("POST", path, response, json.constructType(type));
	}

	/** Giá trị đặt được trong dấu nháy kép của header multipart. */
	static String headerValue(String value) {
		StringBuilder text = new StringBuilder(value == null ? "" : value);
		for (int i = 0; i < text.length(); i++) {
			char c = text.charAt(i);
			if (c < 0x20 || c == 0x7F || c == '"' || c == '\\') {
				text.setCharAt(i, '_');
			}
		}
		return text.toString();
	}

	private <T> T send(String method, String path, Object body, JavaType responseType, String token) {
		HttpRequest.BodyPublisher publisher = body == null ? HttpRequest.BodyPublishers.noBody()
				: HttpRequest.BodyPublishers.ofString(json.writeValueAsString(body), StandardCharsets.UTF_8);
		byte[] response = exchange(method, path, publisher, body == null ? null : "application/json", JSON_ACCEPT,
				token);
		return parse(method, path, response, responseType);
	}

	private <T> T parse(String method, String path, byte[] response, JavaType responseType) {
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
		return exchange(method, path, body, contentType, accept, token, REQUEST_TIMEOUT);
	}

	private byte[] exchange(String method, String path, HttpRequest.BodyPublisher body, String contentType,
			String accept, String token, Duration timeout) {
		HttpRequest.Builder request = HttpRequest.newBuilder(baseUri.resolve(path)).timeout(timeout)
				.header("Accept", accept).method(method, body);
		ClientIdentity client = identity;
		if (client.app() != null) {
			request.header(ReleaseProtocol.HEADER_CLIENT_APP, client.app());
		}
		if (client.version() != null) {
			request.header(ReleaseProtocol.HEADER_CLIENT_VERSION, client.version());
		}
		if (client.platform() != null) {
			request.header(ReleaseProtocol.HEADER_CLIENT_PLATFORM, client.platform());
		}
		if (token != null) {
			request.header("Authorization", "Bearer " + token);
		}
		if (contentType != null) {
			request.header("Content-Type", contentType);
		}
		HttpResponse<byte[]> response;
		try {
			response = http.send(request.build(), HttpResponse.BodyHandlers.ofByteArray());
		} catch (HttpTimeoutException e) {
			// Có thể server vẫn đang xử lí (ví dụ ghi một file nhập lớn): không nói là mất kết nối
			throw new ApiException(0, null, "Máy chủ chưa trả lời sau " + timeout.toSeconds()
					+ " giây. Thao tác có thể vẫn đang chạy trên máy chủ, hãy kiểm tra lại trước khi thử lần nữa.", e);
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
		// Lỗi dữ liệu nhập: hiển thị lỗi của trường đầu tiên thay cho câu chung "Dữ liệu gửi lên không hợp lệ".
		// Lỗi nghiệp vụ khác cũng có thể kèm errors (ví dụ voucher: errors.reason) nhưng detail mới là thông báo
		if (error != null && error.errors() != null && !error.errors().isEmpty()
				&& (error.errorCode() == null || error.errorCode() == ApiErrorCode.VALIDATION_FAILED)) {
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
