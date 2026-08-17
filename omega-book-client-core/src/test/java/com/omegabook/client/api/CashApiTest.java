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

import com.omegabook.common.dto.cash.CashCountLine;
import com.omegabook.common.dto.cash.CloseCashSessionRequest;
import com.omegabook.common.dto.cash.Confirmation;
import com.omegabook.common.dto.cash.OpenCashSessionRequest;
import com.omegabook.common.enums.CashSessionStatus;
import com.omegabook.common.error.ApiErrorCode;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

class CashApiTest {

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

	/** Ghi lại mọi yêu cầu và trả về {@code status, body}. */
	private void answer(int status, String body) {
		server.createContext("/api/", exchange -> {
			String request = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
			requests.add(exchange.getRequestMethod() + " " + exchange.getRequestURI() + " " + request);
			write(exchange, status, body);
		});
	}

	@Test
	void listsSendOnlyFilledFilters() {
		answer(200, "{\"content\":[],\"page\":0,\"size\":50,\"totalElements\":0,\"totalPages\":0}");

		api.cashSessions("ST001", null, CashSessionStatus.CLOSED, true, LocalDate.of(2026, 12, 1), null, 0, 50);
		api.cashSessions(null, null, null, false, null, null, 1, 50);
		api.loginSessions(null, "NV020032023001", null, LocalDate.of(2026, 12, 14), true, 0, 50);
		api.dayCloses("ST002", null, null, 0, 20);

		assertEquals("GET /api/cash-sessions?storeId=ST001&status=CLOSED&pendingReview=true&from=2026-12-01"
				+ "&page=0&size=50 ", requests.get(0));
		assertEquals("GET /api/cash-sessions?page=1&size=50 ", requests.get(1));
		assertEquals("GET /api/sessions?employeeId=NV020032023001&to=2026-12-14&openOnly=true&page=0&size=50 ",
				requests.get(2));
		assertEquals("GET /api/day-closes?storeId=ST002&page=0&size=20 ", requests.get(3));
	}

	@Test
	void sessionActionsSendCountsAndConfirmation() {
		answer(409, """
				{"code":"CASH_SESSION_ALREADY_OPEN","title":"Conflict","status":409,
				 "detail":"Quầy đang có ca chưa kết"}""");

		ApiException open = assertThrows(ApiException.class, () -> api.openCashSession(
				new OpenCashSessionRequest("ST001-Q1", List.of(new CashCountLine(500_000, 2)), null)));
		assertThrows(ApiException.class, () -> api.closeCashSession("CA141220260000", new CloseCashSessionRequest(
				List.of(new CashCountLine(100_000, 3)), 100_000, null, new Confirmation("NV2", "secret"))));
		assertThrows(ApiException.class, () -> api.endLoginSession("CA141220260001"));

		assertTrue(open.is(ApiErrorCode.CASH_SESSION_ALREADY_OPEN));
		assertEquals("POST /api/cash-sessions {\"registerId\":\"ST001-Q1\",\"counts\":[{\"denomination\":500000,"
				+ "\"quantity\":2}],\"note\":null}", requests.get(0));
		assertEquals("POST /api/cash-sessions/CA141220260000/close {\"counts\":[{\"denomination\":100000,"
				+ "\"quantity\":3}],\"keptFloat\":100000.0,\"note\":null,\"witness\":{\"employeeId\":\"NV2\","
				+ "\"password\":\"secret\"}}", requests.get(1));
		assertEquals("POST /api/sessions/CA141220260001/end {}", requests.get(2));
	}
}
