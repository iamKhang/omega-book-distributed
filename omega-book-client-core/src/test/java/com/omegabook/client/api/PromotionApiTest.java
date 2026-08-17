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

import com.omegabook.common.dto.promotion.PromotionRequest;
import com.omegabook.common.enums.DiscountType;
import com.omegabook.common.enums.PromotionKind;
import com.omegabook.common.enums.PromotionStatus;
import com.omegabook.common.error.ApiErrorCode;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

class PromotionApiTest {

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

	private void respond(int status, String body) {
		server.createContext("/api/", exchange -> {
			String request = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
			requests.add(exchange.getRequestMethod() + " " + exchange.getRequestURI() + " " + request);
			write(exchange, status, body);
		});
	}

	@Test
	void searchSendsOnlyFilledFilters() {
		respond(200, "{\"content\":[],\"page\":0,\"size\":50,\"totalElements\":0,\"totalPages\":0}");

		api.promotions("tết", PromotionKind.ORDER, PromotionStatus.RUNNING, null, 0, 50);
		api.promotions(" ", null, null, "CH1", 1, 20);

		assertEquals("GET /api/promotions?q=t%E1%BA%BFt&kind=ORDER&status=RUNNING&page=0&size=50 ", requests.get(0));
		assertEquals("GET /api/promotions?storeId=CH1&page=1&size=20 ", requests.get(1));
	}

	@Test
	void writesUseResourcePathsAndReportConflicts() {
		respond(409, """
				{"code":"PROMOTION_NOT_EDITABLE","title":"Conflict","status":409,
				 "detail":"Chương trình đang chạy chỉ được đổi tên, ngày kết thúc và cho đổi trả"}""");
		PromotionRequest request = new PromotionRequest("Giảm 10% sách", null, PromotionKind.PRODUCT,
				DiscountType.PERCENT, 10, null, 0, false, null, false, true, LocalDate.of(2026, 12, 20),
				LocalDate.of(2026, 12, 31), List.of("CH1"), List.of("SP1"));

		assertThrows(ApiException.class, () -> api.createPromotion(request));
		ApiException update = assertThrows(ApiException.class, () -> api.updatePromotion("KM141220260000", request));
		assertThrows(ApiException.class, () -> api.activatePromotion("KM141220260000"));
		assertThrows(ApiException.class, () -> api.stopPromotion("KM141220260000", "Hết hàng"));
		assertThrows(ApiException.class, () -> api.deletePromotion("KM141220260000"));

		assertTrue(update.is(ApiErrorCode.PROMOTION_NOT_EDITABLE));
		assertTrue(requests.get(0).startsWith("POST /api/promotions {\"name\":\"Giảm 10% sách\""));
		assertTrue(requests.get(0).contains("\"storeIds\":[\"CH1\"],\"productIds\":[\"SP1\"]"));
		assertTrue(requests.get(1).startsWith("PUT /api/promotions/KM141220260000 {"));
		assertEquals("POST /api/promotions/KM141220260000/activate {}", requests.get(2));
		assertEquals("POST /api/promotions/KM141220260000/stop {\"reason\":\"Hết hàng\"}", requests.get(3));
		assertEquals("DELETE /api/promotions/KM141220260000 ", requests.get(4));
	}
}
