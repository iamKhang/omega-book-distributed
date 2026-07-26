package com.omegabook.client.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.omegabook.common.enums.PaymentMethod;
import com.omegabook.common.enums.RefundStatus;
import com.omegabook.common.enums.ReturnStatus;
import com.omegabook.common.enums.ReturnType;
import com.omegabook.common.error.ApiErrorCode;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

class ReturnsApiTest {

	private HttpServer server;
	private OmegaBookApi api;
	private final List<String> requests = new CopyOnWriteArrayList<>();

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

	private static void write(HttpExchange exchange, int status, String body) throws IOException {
		byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
		exchange.getResponseHeaders().add("Content-Type",
				status >= 400 ? "application/problem+json" : "application/json");
		exchange.sendResponseHeaders(status, bytes.length == 0 ? -1 : bytes.length);
		try (OutputStream out = exchange.getResponseBody()) {
			out.write(bytes);
		}
	}

	private static String emptyPage() {
		return "{\"content\":[],\"page\":0,\"size\":50,\"totalElements\":0,\"totalPages\":0}";
	}

	private void record(String path) {
		server.createContext(path, exchange -> {
			String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
			requests.add(exchange.getRequestMethod() + " " + exchange.getRequestURI() + " " + body);
			write(exchange, 200, emptyPage());
		});
	}

	@Test
	void searchesSendOnlyFilledFilters() {
		record("/api/bills");
		record("/api/returns");
		record("/api/refunds");

		api.searchBills(new BillQuery(" ", "0901", null, LocalDate.of(2026, 1, 1), null, 100_000.0, null), 1, 50);
		api.searchReturns(new ReturnQuery("hạng bạc", ReturnType.EXCHANGE, ReturnStatus.PENDING,
				RefundStatus.PENDING, null, LocalDate.of(2026, 2, 1)), 0, 50);
		api.refunds(RefundStatus.REFUNDED, 0, 50);

		assertEquals("GET /api/bills?customer=0901&from=2026-01-01&minTotal=100000.0&page=1&size=50 ",
				requests.get(0));
		assertEquals("GET /api/returns?q=h%E1%BA%A1ng%20b%E1%BA%A1c&type=EXCHANGE&status=PENDING"
				+ "&refundStatus=PENDING&to=2026-02-01&page=0&size=50 ", requests.get(1));
		assertEquals("GET /api/refunds?status=REFUNDED&page=0&size=50 ", requests.get(2));
	}

	@Test
	void approveSendsPaymentMethodAndCompleteSendsReference() {
		server.createContext("/api/", exchange -> {
			String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
			requests.add(exchange.getRequestMethod() + " " + exchange.getRequestURI() + " " + body);
			write(exchange, 409, """
					{"code":"RETURN_ORDER_NOT_PENDING","title":"Conflict","status":409,
					 "detail":"Đơn HDT141220260000 đã được xử lí (Đã xác nhận)"}""");
		});

		ApiException approve = assertThrows(ApiException.class,
				() -> api.approveReturn("HDT141220260000", PaymentMethod.CASH, "ST001-Q1"));
		assertThrows(ApiException.class, () -> api.completeRefund("HDT141220260000", "FT1"));

		assertTrue(approve.is(ApiErrorCode.RETURN_ORDER_NOT_PENDING));
		assertEquals("POST /api/returns/HDT141220260000/approve {\"paymentMethod\":\"CASH\",\"registerId\":\"ST001-Q1\"}",
				requests.get(0));
		assertEquals("POST /api/refunds/HDT141220260000/complete {\"reference\":\"FT1\"}", requests.get(1));
	}
}
