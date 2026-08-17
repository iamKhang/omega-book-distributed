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

import com.omegabook.common.dto.voucher.CancelCodesRequest;
import com.omegabook.common.dto.voucher.IssueCodesRequest;
import com.omegabook.common.enums.VoucherBatchStatus;
import com.omegabook.common.enums.VoucherCodeStatus;
import com.omegabook.common.error.ApiErrorCode;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

class VoucherApiTest {

	private static final String EMPTY_PAGE = "{\"content\":[],\"page\":0,\"size\":50,\"totalElements\":0,\"totalPages\":0}";
	private static final String CONFLICT = """
			{"code":"VOUCHER_BATCH_NOT_EDITABLE","title":"Conflict","status":409,
			 "detail":"Đợt phát hành voucher không ở trạng thái cho phép thao tác này"}""";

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
	void listsSendOnlyFilledFilters() {
		respond(200, EMPTY_PAGE);

		api.voucherBatches("tết", VoucherBatchStatus.ACTIVE, null, 0, 50);
		api.voucherBatches(" ", null, "CH1", 1, 20);
		api.voucherCodes("VC1", VoucherCodeStatus.EXPIRED, "K7QM", 0, 100);
		api.voucherCodes("VC1", null, null, 2, 100);
		api.voucherBatchEvents("VC1", 0, 50);

		assertEquals("GET /api/voucher-batches?q=t%E1%BA%BFt&status=ACTIVE&page=0&size=50 ", requests.get(0));
		assertEquals("GET /api/voucher-batches?storeId=CH1&page=1&size=20 ", requests.get(1));
		assertEquals("GET /api/voucher-batches/VC1/codes?status=EXPIRED&q=K7QM&page=0&size=100 ", requests.get(2));
		assertEquals("GET /api/voucher-batches/VC1/codes?page=2&size=100 ", requests.get(3));
		assertEquals("GET /api/voucher-batches/VC1/events?page=0&size=50 ", requests.get(4));
	}

	@Test
	void batchActionsUseResourcePaths() {
		respond(409, CONFLICT);

		ApiException activate = assertThrows(ApiException.class, () -> api.activateVoucherBatch("VC1"));
		assertThrows(ApiException.class, () -> api.stopVoucherBatch("VC1", "Phát nhầm"));
		assertThrows(ApiException.class, () -> api.deleteVoucherBatch("VC1"));
		assertThrows(ApiException.class, () -> api.voucherBatch("VC1"));

		assertTrue(activate.is(ApiErrorCode.VOUCHER_BATCH_NOT_EDITABLE));
		assertEquals("POST /api/voucher-batches/VC1/activate {}", requests.get(0));
		assertEquals("POST /api/voucher-batches/VC1/stop {\"reason\":\"Phát nhầm\"}", requests.get(1));
		assertEquals("DELETE /api/voucher-batches/VC1 ", requests.get(2));
		assertEquals("GET /api/voucher-batches/VC1 ", requests.get(3));
	}

	@Test
	void codeActionsSendBodies() {
		respond(409, CONFLICT);

		assertThrows(ApiException.class, () -> api.generateVoucherCodes("VC1", 500));
		assertThrows(ApiException.class, () -> api.importVoucherCodes("VC1", List.of("SALE50", "TET2026")));
		assertThrows(ApiException.class, () -> api.issueVoucherCodes("VC1",
				new IssueCodesRequest(false, null, null, null, "KH1", "Tặng khách")));
		assertThrows(ApiException.class, () -> api.cancelVoucherCodes("VC1",
				new CancelCodesRequest(List.of(3L, 4L), null, null, "In lỗi")));
		assertThrows(ApiException.class, () -> api.exportVoucherCodes("VC1"));

		assertEquals("POST /api/voucher-batches/VC1/codes/generate {\"quantity\":500}", requests.get(0));
		assertEquals("POST /api/voucher-batches/VC1/codes/import {\"codes\":[\"SALE50\",\"TET2026\"]}",
				requests.get(1));
		assertTrue(requests.get(2).startsWith("POST /api/voucher-batches/VC1/codes/issue {\"all\":false"));
		assertTrue(requests.get(2).contains("\"customerId\":\"KH1\",\"note\":\"Tặng khách\""));
		assertEquals("POST /api/voucher-batches/VC1/codes/cancel "
				+ "{\"codeIds\":[3,4],\"fromCode\":null,\"toCode\":null,\"reason\":\"In lỗi\"}", requests.get(3));
		assertEquals("GET /api/voucher-batches/VC1/codes/export ", requests.get(4));
	}

	@Test
	void lookupUnlockLocksAndReport() {
		respond(404, """
				{"code":"VOUCHER_CODE_NOT_FOUND","status":404,"detail":"Không tìm thấy mã voucher"}""");

		ApiException lookup = assertThrows(ApiException.class, () -> api.lookupVoucherCode(" TET26-K7QM 8XPA "));
		assertThrows(ApiException.class, () -> api.unlockVoucherEntry("NV1"));
		assertThrows(ApiException.class, () -> api.voucherEntryLocks("CH1"));
		assertThrows(ApiException.class,
				() -> api.voucherReport(null, LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 15)));

		assertEquals("Không tìm thấy mã voucher", lookup.getMessage());
		assertEquals("GET /api/voucher-codes/TET26-K7QM%208XPA ", requests.get(0));
		assertEquals("POST /api/voucher-codes/unlock {\"employeeId\":\"NV1\"}", requests.get(1));
		assertEquals("GET /api/voucher-entry-locks?storeId=CH1 ", requests.get(2));
		assertEquals("GET /api/reports/vouchers?from=2026-12-01&to=2026-12-15 ", requests.get(3));
	}
}
