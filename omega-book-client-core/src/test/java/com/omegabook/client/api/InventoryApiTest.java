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

import com.omegabook.common.dto.inventory.CountLine;
import com.omegabook.common.dto.inventory.CountRequest;
import com.omegabook.common.dto.payables.SupplierPaymentRequest;
import com.omegabook.common.enums.MovementType;
import com.omegabook.common.enums.ProductKind;
import com.omegabook.common.enums.PurchaseOrderStatus;
import com.omegabook.common.enums.StockBucket;
import com.omegabook.common.enums.SupplierPaymentMethod;
import com.omegabook.common.enums.TransferStatus;
import com.omegabook.common.error.ApiErrorCode;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Các API nhập hàng, kho và công nợ: tham số lọc, nội dung gửi đi, mã lỗi. */
class InventoryApiTest {

	private static final JsonMapper JSON = JsonMapper.builder().build();

	private HttpServer server;
	private OmegaBookApi api;
	private final List<String> requests = new CopyOnWriteArrayList<>();
	private final List<String> bodies = new CopyOnWriteArrayList<>();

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

	/** Ghi lại mọi request dưới {@code path} và trả {@code response}. */
	private void record(String path, int status, String response) {
		server.createContext(path, exchange -> {
			bodies.add(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
			requests.add(exchange.getRequestMethod() + " " + exchange.getRequestURI());
			write(exchange, status, response);
		});
	}

	private static String emptyPage() {
		return "{\"content\":[],\"page\":0,\"size\":50,\"totalElements\":0,\"totalPages\":0}";
	}

	@Test
	void listsSendOnlyFilledFilters() {
		record("/api/purchase-orders", 200, emptyPage());
		record("/api/transfers", 200, emptyPage());
		record("/api/stock/levels", 200, emptyPage());
		record("/api/stock/movements", 200, emptyPage());
		record("/api/stock/summary", 200, "[]");
		record("/api/payables", 200, "[]");

		api.purchaseOrders(new DocumentQuery("PO 01", PurchaseOrderStatus.RECEIVING, "NCC0001", "ST001",
				LocalDate.of(2026, 12, 1), null), 2, 50);
		api.transfers(DocumentQuery.status(TransferStatus.IN_TRANSIT), 0, 50);
		api.stockLevels(null, "Dế", ProductKind.BOOK, true, 0, 50);
		api.stockLevels("ST002", null, null, false, 1, 50);
		api.stockMovements(new StockMovementQuery("ST001", "SP11010001", MovementType.PURCHASE_RECEIPT,
				StockBucket.DAMAGED, null, null, LocalDate.of(2026, 12, 14)), 0, 100);
		api.stockSummary("ST001", StockBucket.SELLABLE, LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 14));
		api.payables("Kim", true);
		api.payables(null, false);

		assertEquals(List.of(
				"GET /api/purchase-orders?q=PO%2001&status=RECEIVING&supplierId=NCC0001&storeId=ST001&from=2026-12-01"
						+ "&page=2&size=50",
				"GET /api/transfers?status=IN_TRANSIT&page=0&size=50",
				"GET /api/stock/levels?q=D%E1%BA%BF&kind=BOOK&lowOnly=true&page=0&size=50",
				"GET /api/stock/levels?storeId=ST002&page=1&size=50",
				"GET /api/stock/movements?storeId=ST001&productId=SP11010001&type=PURCHASE_RECEIPT&bucket=DAMAGED"
						+ "&to=2026-12-14&page=0&size=100",
				"GET /api/stock/summary?storeId=ST001&bucket=SELLABLE&from=2026-12-01&to=2026-12-14",
				"GET /api/payables?q=Kim&outstandingOnly=true", "GET /api/payables"), requests);
	}

	@Test
	void actionsUseTheRightMethodPathAndBody() throws Exception {
		// Chỉ kiểm tra request gửi đi; server giả trả lỗi để không phải dựng DTO cho từng loại.
		record("/api/", 409, """
				{"code":"CONCURRENT_UPDATE","title":"Conflict","status":409,"detail":"Thử lại"}""");

		assertThrows(ApiException.class, () -> api.placePurchaseOrder("PO141220260001"));
		assertThrows(ApiException.class, () -> api.cancelPurchaseOrder("PO141220260001", "NCC hết hàng"));
		assertThrows(ApiException.class, () -> api.setMinQuantity("SP11010001", 5));
		assertThrows(ApiException.class, () -> api.countStocktake("KK141220260001", new CountRequest(
				List.of(new CountLine("SP11010001", 7, "Rách bìa"), new CountLine("SP20010001", null, null)))));
		assertThrows(ApiException.class, () -> api.balanceStocktake("KK141220260001"));
		assertThrows(ApiException.class, () -> api.cancelTransfer("CK141220260001", "Nhầm cửa hàng"));

		assertEquals(List.of("POST /api/purchase-orders/PO141220260001/place",
				"POST /api/purchase-orders/PO141220260001/cancel", "PUT /api/stock/levels/SP11010001/min-quantity",
				"PUT /api/stocktakes/KK141220260001/counts", "POST /api/stocktakes/KK141220260001/balance",
				"POST /api/transfers/CK141220260001/cancel"), requests);
		assertEquals("NCC hết hàng", JSON.readTree(bodies.get(1)).get("reason").asString());
		assertEquals(5, JSON.readTree(bodies.get(2)).get("minQuantity").asInt());
		JsonNode lines = JSON.readTree(bodies.get(3)).get("lines");
		assertEquals(2, lines.size());
		assertEquals(7, lines.get(0).get("countedQuantity").asInt());
		assertEquals("Rách bìa", lines.get(0).get("reason").asString());
		assertTrue(lines.get(1).get("countedQuantity").isNull(), "gửi null để xoá số đếm của dòng");
		assertEquals("Nhầm cửa hàng", JSON.readTree(bodies.get(5)).get("reason").asString());
	}

	@Test
	void paymentOverBalanceIsReportedWithItsCode() throws Exception {
		record("/api/payables/", 422, """
				{"code":"PAYMENT_EXCEEDS_BALANCE","title":"Unprocessable Content","status":422,
				 "detail":"Công nợ hiện tại của Nhà sách Kim Đồng là 1.000.000đ","balance":1000000.0}""");

		ApiException error = assertThrows(ApiException.class, () -> api.paySupplier("NCC0001",
				new SupplierPaymentRequest(1_500_000.0, SupplierPaymentMethod.BANK_TRANSFER, "FT123", null)));

		assertTrue(error.is(ApiErrorCode.PAYMENT_EXCEEDS_BALANCE));
		assertEquals(422, error.status());
		assertEquals("POST /api/payables/NCC0001/payments", requests.get(0));
		JsonNode body = JSON.readTree(bodies.get(0));
		assertEquals(1_500_000.0, body.get("amount").asDouble());
		assertEquals("BANK_TRANSFER", body.get("method").asString());
		assertEquals("FT123", body.get("reference").asString());
	}
}
