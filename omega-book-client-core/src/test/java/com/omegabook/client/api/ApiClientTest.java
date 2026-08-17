package com.omegabook.client.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.omegabook.common.dto.catalog.CustomerDto;
import com.omegabook.common.dto.sales.DraftSummaryDto;
import com.omegabook.common.enums.CustomerRank;
import com.omegabook.common.error.ApiErrorCode;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

class ApiClientTest {

	private HttpServer server;
	private OmegaBookApi api;
	private final AtomicReference<String> lastAuthorization = new AtomicReference<>();

	@BeforeEach
	void startServer() throws IOException {
		server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
		server.start();
		api = new OmegaBookApi(new ApiClient(URI.create("http://127.0.0.1:" + server.getAddress().getPort())));
	}

	@AfterEach
	void stopServer() {
		server.stop(0);
	}

	private void respond(String path, int status, String contentType, String body) {
		server.createContext(path, exchange -> {
			lastAuthorization.set(exchange.getRequestHeaders().getFirst("Authorization"));
			write(exchange, status, contentType, body);
		});
	}

	private static void write(HttpExchange exchange, int status, String contentType, String body) throws IOException {
		byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
		exchange.getResponseHeaders().add("Content-Type", contentType);
		exchange.sendResponseHeaders(status, bytes.length == 0 ? -1 : bytes.length);
		try (OutputStream out = exchange.getResponseBody()) {
			out.write(bytes);
		}
	}

	@Test
	void readsRecordsEnumsAndDatesAndIgnoresUnknownFields() {
		respond("/api/customers", 200, "application/json", """
				{"customerId":"KH1","name":"Trương Văn Tâm","phoneNumber":"0565970622","score":27000,
				 "rank":"GOLD","defaultCustomer":false,"fieldAddedLater":1}""");
		respond("/api/sales/drafts", 200, "application/json", """
				[{"orderId":"HD141220260001","createdAt":"2026-12-14T15:04:44.123","customerId":"KH1",
				  "customerName":"A","employeeId":"NV1","employeeName":"B","itemCount":2}]""");

		CustomerDto customer = api.findCustomerByPhone("0565970622");
		List<DraftSummaryDto> drafts = api.drafts();

		assertEquals("Trương Văn Tâm", customer.name());
		assertEquals(CustomerRank.GOLD, customer.rank());
		assertEquals(LocalDateTime.of(2026, 12, 14, 15, 4, 44, 123_000_000), drafts.get(0).createdAt());
	}

	@Test
	void problemDetailsBecomeApiExceptionWithBusinessCode() {
		respond("/api/sales/quote", 409, "application/problem+json", """
				{"type":"about:blank","title":"Conflict","status":409,"detail":"Sản phẩm SP1 chỉ còn 2 trong kho",
				 "code":"INSUFFICIENT_STOCK","productId":"SP1","available":2}""");

		ApiException error = assertThrows(ApiException.class, () -> api.quote(null));

		assertEquals(409, error.status());
		assertEquals(ApiErrorCode.INSUFFICIENT_STOCK, error.code());
		assertEquals("Sản phẩm SP1 chỉ còn 2 trong kho", error.getMessage());
		assertEquals("SP1", error.error().productId());
		assertEquals(2, error.error().available());
	}

	@Test
	void customerNotFoundIsReturnedAsNull() {
		respond("/api/customers", 404, "application/problem+json", """
				{"status":404,"detail":"Không tìm thấy khách hàng","code":"CUSTOMER_NOT_FOUND"}""");

		assertNull(api.findCustomerByPhone("0999999999"));
	}

	@Test
	void sendsBearerTokenAndReportsExpiredSessionOnce() {
		AtomicInteger expired = new AtomicInteger();
		api.client().setSessionExpiredListener(expired::incrementAndGet);
		api.client().setAccessToken("token-1");
		respond("/api/auth/me", 401, "application/problem+json", """
				{"status":401,"detail":"Phiên đăng nhập đã hết hạn","code":"UNAUTHENTICATED"}""");

		ApiException error = assertThrows(ApiException.class, api::me);

		assertTrue(error.isSessionExpired());
		assertEquals("Bearer token-1", lastAuthorization.get());
		assertEquals(1, expired.get());
		assertFalse(api.client().hasAccessToken());
	}

	@Test
	void wrongPasswordIsNotTreatedAsExpiredSession() {
		AtomicInteger expired = new AtomicInteger();
		api.client().setSessionExpiredListener(expired::incrementAndGet);
		respond("/api/auth/login", 401, "application/problem+json", """
				{"status":401,"detail":"Mã nhân viên hoặc mật khẩu không chính xác","code":"INVALID_CREDENTIALS"}""");

		ApiException error = assertThrows(ApiException.class, () -> api.login("NV1", "sai", false));

		assertEquals(ApiErrorCode.INVALID_CREDENTIALS, error.code());
		assertFalse(error.isSessionExpired());
		assertEquals(0, expired.get());
	}

	@Test
	void nonJsonErrorFallsBackToGenericMessage() {
		respond("/api/sales/drafts", 502, "text/html", "<html>Bad gateway</html>");

		ApiException error = assertThrows(ApiException.class, api::drafts);

		assertEquals(502, error.status());
		assertNull(error.code());
		assertEquals("Máy chủ gặp lỗi, vui lòng thử lại sau", error.getMessage());
	}

	@Test
	void unreachableServerIsAConnectionError() throws IOException {
		int freePort;
		try (ServerSocket socket = new ServerSocket(0)) {
			freePort = socket.getLocalPort();
		}
		OmegaBookApi offline = new OmegaBookApi(new ApiClient(URI.create("http://127.0.0.1:" + freePort)));

		ApiException error = assertThrows(ApiException.class, offline::defaultCustomer);

		assertTrue(error.isConnectionError());
		assertTrue(error.getMessage().startsWith("Không thể kết nối đến máy chủ"));
	}

	@Test
	void logoutOfOldSessionKeepsTokenOfNewSession() {
		respond("/api/auth/logout", 204, "application/json", "");
		api.client().setAccessToken("new-token");

		api.logout("old-token");

		assertEquals("Bearer old-token", lastAuthorization.get());
		assertEquals("new-token", api.client().accessToken());
	}

	@Test
	void logoutClearsTokenEvenWhenServerFails() {
		api.client().setAccessToken("token-1");
		respond("/api/auth/logout", 500, "application/problem+json", "{\"status\":500,\"code\":\"INTERNAL_ERROR\"}");

		assertThrows(ApiException.class, api::logout);

		assertFalse(api.client().hasAccessToken());
	}

	@Test
	void businessErrorWithErrorsMapKeepsDetailAsMessage() {
		respond("/api/sales/quote", 422, "application/problem+json", """
				{"status":422,"detail":"Mã voucher đã được dùng ở hoá đơn HD1","code":"VOUCHER_NOT_APPLICABLE",
				 "errors":{"reason":"USED","code":"TET26-K7QM-8XPA-R"}}""");

		ApiException error = assertThrows(ApiException.class, () -> api.quote(null));

		assertEquals(ApiErrorCode.VOUCHER_NOT_APPLICABLE, error.code());
		assertEquals("Mã voucher đã được dùng ở hoá đơn HD1", error.getMessage());
		assertEquals("USED", error.error().errors().get("reason"));
	}

	@Test
	void validationErrorStillShowsFirstFieldMessage() {
		respond("/api/sales/quote", 400, "application/problem+json", """
				{"status":400,"detail":"Dữ liệu gửi lên không hợp lệ","code":"VALIDATION_FAILED",
				 "errors":{"codes[3]":"Mã chỉ được gồm chữ A-Z và số 0-9"}}""");

		ApiException error = assertThrows(ApiException.class, () -> api.quote(null));

		assertEquals("Mã chỉ được gồm chữ A-Z và số 0-9", error.getMessage());
	}
}
